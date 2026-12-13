package br.com.performacloud.platform.core.agenda.internal.aplicacao;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import br.com.performacloud.platform.core.agenda.Agendas;
import br.com.performacloud.platform.core.agenda.EventoDeAgenda;
import br.com.performacloud.platform.core.agenda.internal.aplicacao.ClienteDeAgenda.AppOAuth;
import br.com.performacloud.platform.core.agenda.internal.aplicacao.ClienteDeAgenda.Tokens;
import br.com.performacloud.platform.core.agenda.internal.dominio.AgendaException;
import br.com.performacloud.platform.core.agenda.internal.dominio.AgendaException.Motivo;
import br.com.performacloud.platform.core.agenda.internal.dominio.AutorizacaoPendente;
import br.com.performacloud.platform.core.agenda.internal.dominio.AutorizacaoPendenteRepositorio;
import br.com.performacloud.platform.core.agenda.internal.dominio.Conexao;
import br.com.performacloud.platform.core.agenda.internal.dominio.ConexaoRepositorio;
import br.com.performacloud.platform.core.agenda.internal.dominio.Provedor;
import br.com.performacloud.platform.core.configuracoes.Integracoes;
import br.com.performacloud.platform.core.configuracoes.Segredos;

/**
 * Casos de uso da Agenda: conectar (OAuth por pessoa), desconectar e consultar eventos. Sem {@code @Transactional} de
 * propósito: quase todo caso de uso chama o provedor pela rede, e cada gravação é um comando só.
 */
@Service
public class AgendaService implements Agendas {

    /** Intervalo máximo de uma consulta: um trimestre. */
    static final Duration INTERVALO_MAXIMO = Duration.ofDays(93);

    private final Map<Provedor, ClienteDeAgenda> clientes = new EnumMap<>(Provedor.class);
    private final ConexaoRepositorio conexoes;
    private final AutorizacaoPendenteRepositorio pendentes;
    private final Integracoes integracoes;
    private final Segredos segredos;
    private final Clock clock;
    private final String urlDoServiceManager;
    private final ZoneId fuso;

    AgendaService(List<ClienteDeAgenda> clientes, ConexaoRepositorio conexoes, AutorizacaoPendenteRepositorio pendentes,
                  Integracoes integracoes, Segredos segredos, Clock clock,
                  @Value("${performa.agenda.url-do-service-manager:http://localhost:8081}") String urlDoServiceManager,
                  @Value("${performa.agenda.fuso:America/Sao_Paulo}") String fuso) {
        clientes.forEach(c -> {
            if (this.clientes.put(c.provedor(), c) != null) {
                throw new IllegalStateException("Dois adaptadores para a agenda " + c.provedor());
            }
        });
        this.conexoes = conexoes;
        this.pendentes = pendentes;
        this.integracoes = integracoes;
        this.segredos = segredos;
        this.clock = clock;
        this.urlDoServiceManager = urlDoServiceManager.replaceAll("/+$", "");
        this.fuso = ZoneId.of(fuso);
    }

    /** Um provedor na tela de Agenda: se o administrador já o configurou e se a pessoa está conectada. */
    public record SituacaoDoProvedor(Provedor provedor, boolean disponivel, String enderecoDeRetorno,
                                     Optional<Conexao> conexao) {
    }

    public List<SituacaoDoProvedor> situacao(String usuarioId) {
        List<Conexao> daPessoa = conexoes.daPessoa(usuarioId);
        return clientes.keySet().stream()
                .map(p -> new SituacaoDoProvedor(p, app(p).isPresent(), enderecoDeRetorno(p),
                        daPessoa.stream().filter(c -> c.provedor() == p).findFirst()))
                .toList();
    }

    /** Começa a conexão: devolve o endereço do provedor para onde o navegador vai. */
    public String conectar(String usuarioId, Provedor provedor) {
        AppOAuth app = exigirApp(provedor);
        Instant agora = clock.instant();
        pendentes.apagarVencidas(agora);
        AutorizacaoPendente.Nova nova = AutorizacaoPendente.nova(usuarioId, provedor, agora);
        pendentes.guardar(nova.autorizacao());
        return cliente(provedor).urlDeAutorizacao(app, enderecoDeRetorno(provedor), nova.state(), nova.desafio());
    }

    /** Volta do provedor: confere o {@code state}, troca o código pelos tokens e guarda a conexão. */
    public Conexao concluir(String usuarioId, Provedor provedor, String state, String codigo) {
        Instant agora = clock.instant();
        AutorizacaoPendente pendente = Optional.ofNullable(state).filter(s -> !s.isBlank())
                .flatMap(s -> pendentes.consumir(AutorizacaoPendente.hash(s)))
                .orElseThrow(() -> new AgendaException(Motivo.AUTORIZACAO_INVALIDA,
                        "Este link de conexão já foi usado ou não existe. Comece de novo em Agenda."));
        pendente.conferir(usuarioId, provedor, agora);
        if (codigo == null || codigo.isBlank()) {
            throw new AgendaException(Motivo.AUTORIZACAO_INVALIDA, provedor.nome() + " não devolveu a autorização.");
        }
        AppOAuth app = exigirApp(provedor);
        ClienteDeAgenda cliente = cliente(provedor);
        Tokens tokens = cliente.trocarCodigo(app, enderecoDeRetorno(provedor), codigo, pendente.verificador());
        String conta = cliente.conta(tokens.accessToken());
        var id = Conexao.novoId();
        Conexao conexao = Conexao.nova(id, usuarioId, provedor, conta,
                cifrar(tokens.refreshToken(), id, "refresh"), cifrar(tokens.accessToken(), id, "access"),
                tokens.expiraEm(), tokens.escopos(), agora);
        conexoes.salvar(conexao);
        return conexao;
    }

    public void desconectar(String usuarioId, Provedor provedor) {
        Conexao conexao = conexoes.buscar(usuarioId, provedor)
                .orElseThrow(() -> new AgendaException(Motivo.NAO_CONECTADA, "Você não está conectado a " + provedor.nome() + "."));
        conexoes.remover(usuarioId, provedor);
        // Melhor esforço: a conexão já saiu daqui mesmo que o provedor não responda.
        app(provedor).ifPresent(app -> {
            try {
                cliente(provedor).revogar(app, decifrar(conexao.refreshTokenCifrado(), conexao.id(), "refresh"));
            } catch (RuntimeException e) {
                // A pessoa ainda pode tirar o acesso pela conta dela no Google ou na Microsoft.
            }
        });
    }

    /** Uma agenda que não pôde ser lida, com o motivo. As outras continuam aparecendo. */
    public record Aviso(Provedor provedor, String conta, Motivo motivo, String mensagem) {
    }

    public record Consulta(Instant de, Instant ate, List<EventoDeAgenda> eventos, List<Aviso> avisos) {
    }

    public Consulta consultar(String usuarioId, Instant de, Instant ate) {
        if (de == null || ate == null || !ate.isAfter(de)) {
            throw new IllegalArgumentException("Informe um intervalo em que o fim venha depois do início.");
        }
        if (Duration.between(de, ate).compareTo(INTERVALO_MAXIMO) > 0) {
            throw new IllegalArgumentException("Consulte no máximo " + INTERVALO_MAXIMO.toDays() + " dias por vez.");
        }
        List<EventoDeAgenda> eventos = new ArrayList<>();
        List<Aviso> avisos = new ArrayList<>();
        for (Conexao conexao : conexoes.daPessoa(usuarioId)) {
            if (!clientes.containsKey(conexao.provedor())) {
                continue;
            }
            try {
                eventos.addAll(eventosDa(conexao, de, ate));
            } catch (AgendaException e) {
                avisos.add(new Aviso(conexao.provedor(), conexao.conta(), e.motivo(), e.getMessage()));
            }
        }
        eventos.sort(Comparator.comparing(EventoDeAgenda::inicio).thenComparing(EventoDeAgenda::fim));
        return new Consulta(de, ate, List.copyOf(eventos), List.copyOf(avisos));
    }

    @Override
    public List<EventoDeAgenda> eventos(String usuarioId, Instant de, Instant ate) {
        return consultar(usuarioId, de, ate).eventos();
    }

    private List<EventoDeAgenda> eventosDa(Conexao conexao, Instant de, Instant ate) {
        if (conexao.situacao() == Conexao.Situacao.RECONECTAR) {
            throw reconectar(conexao.provedor());
        }
        ClienteDeAgenda cliente = cliente(conexao.provedor());
        boolean renovou = false;
        if (!conexao.accessTokenValido(clock.instant())) {
            renovar(conexao);
            renovou = true;
        }
        try {
            return cliente.eventos(decifrar(conexao.accessTokenCifrado(), conexao.id(), "access"), de, ate, fuso);
        } catch (AgendaException e) {
            // Token recusado antes de vencer (ex.: revogado e devolvido): renova uma vez e tenta de novo.
            if (e.motivo() != Motivo.RECONECTAR || renovou) {
                throw e;
            }
            renovar(conexao);
            return cliente.eventos(decifrar(conexao.accessTokenCifrado(), conexao.id(), "access"), de, ate, fuso);
        }
    }

    private void renovar(Conexao conexao) {
        AppOAuth app = exigirApp(conexao.provedor());
        Instant agora = clock.instant();
        Tokens tokens;
        try {
            tokens = cliente(conexao.provedor()).renovar(app, decifrar(conexao.refreshTokenCifrado(), conexao.id(), "refresh"));
        } catch (AgendaException e) {
            if (e.motivo() == Motivo.RECONECTAR) {
                conexao.precisaReconectar(agora);
                conexoes.salvar(conexao);
            }
            throw e;
        }
        conexao.renovada(cifrar(tokens.accessToken(), conexao.id(), "access"), tokens.expiraEm(),
                tokens.refreshToken() == null ? null : cifrar(tokens.refreshToken(), conexao.id(), "refresh"), agora);
        conexoes.salvar(conexao);
    }

    private static AgendaException reconectar(Provedor provedor) {
        return new AgendaException(Motivo.RECONECTAR,
                provedor.nome() + " não aceita mais o acesso que você deu. Conecte de novo.");
    }

    /** O app OAuth do provedor, se o administrador ligou a integração e o servidor tem a chave de segredos. */
    private Optional<AppOAuth> app(Provedor provedor) {
        if (!segredos.disponivel()) {
            return Optional.empty();
        }
        return integracoes.ativa(provedor.integracao())
                .filter(c -> c.valores().get("client_id") != null && c.valores().get("client_secret") != null)
                .map(c -> new AppOAuth(c.valores().get("client_id"), c.valores().get("client_secret"), c.valores()));
    }

    private AppOAuth exigirApp(Provedor provedor) {
        return app(provedor).orElseThrow(() -> new AgendaException(Motivo.NAO_CONFIGURADA,
                provedor.nome() + " ainda não está configurado. Peça ao administrador para ligar em Configurações > Integrações."));
    }

    private ClienteDeAgenda cliente(Provedor provedor) {
        ClienteDeAgenda c = clientes.get(provedor);
        if (c == null) {
            throw new AgendaException(Motivo.NAO_CONFIGURADA, provedor.nome() + " não está disponível nesta instalação.");
        }
        return c;
    }

    /** Endereço que o provedor chama na volta: passa pelo BFF do Service Manager, que já tem a sessão da pessoa. */
    public String enderecoDeRetorno(Provedor provedor) {
        return urlDoServiceManager + "/api/v1/agenda/retorno/" + provedor.caminho();
    }

    private String cifrar(String token, UUID conexao, String qual) {
        return token == null ? null : segredos.cifrar(token, Conexao.contexto(conexao, qual));
    }

    private String decifrar(String cifrado, UUID conexao, String qual) {
        return segredos.decifrar(cifrado, Conexao.contexto(conexao, qual));
    }
}
