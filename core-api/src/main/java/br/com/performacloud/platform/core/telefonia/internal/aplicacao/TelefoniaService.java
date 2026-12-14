package br.com.performacloud.platform.core.telefonia.internal.aplicacao;

import java.time.Clock;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.configuracoes.Integracoes;
import br.com.performacloud.platform.core.configuracoes.Segredos;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.telefonia.internal.dominio.Central;
import br.com.performacloud.platform.core.telefonia.internal.dominio.Ramal;
import br.com.performacloud.platform.core.telefonia.internal.dominio.RamalEmUsoException;
import br.com.performacloud.platform.core.telefonia.internal.dominio.RamalNaoEncontradoException;
import br.com.performacloud.platform.core.telefonia.internal.dominio.RamalRepositorio;
import br.com.performacloud.platform.core.telefonia.internal.dominio.TelefoniaIndisponivelException;

/** Ramais do time (Configurações &gt; Telefonia) e a linha de quem está logado (softphone). */
@Service
@Transactional
public class TelefoniaService {

    static final String INTEGRACAO = "PABX";

    private final RamalRepositorio repositorio;
    private final Integracoes integracoes;
    private final Segredos segredos;
    private final Clock clock;

    TelefoniaService(RamalRepositorio repositorio, Integracoes integracoes, Segredos segredos, Clock clock) {
        this.repositorio = repositorio;
        this.integracoes = integracoes;
        this.segredos = segredos;
        this.clock = clock;
    }

    /** O que o navegador precisa para registrar o ramal. Contém a senha SIP: só vai para o próprio dono. */
    public record Linha(Central central, String numero, String usuarioSip, String nomeExibicao, String senha) {
    }

    @Transactional(readOnly = true)
    public List<Ramal> listar() {
        return repositorio.listar();
    }

    @Transactional(readOnly = true)
    public boolean centralLigada() {
        return integracoes.ativa(INTEGRACAO).isPresent();
    }

    public boolean cofreDisponivel() {
        return segredos.disponivel();
    }

    /**
     * Cria ou altera o ramal da pessoa.
     *
     * @param versaoEsperada {@code null} para criar
     * @param senhaNova {@code null} ou vazia mantém a atual
     */
    public Ramal salvar(String usuarioId, Long versaoEsperada, Ramal.Dados dados, String senhaNova) {
        String quem = TenantContext.exigir().usuarioId();
        var existente = repositorio.buscar(usuarioId);
        boolean novo = existente.isEmpty();
        if (novo && versaoEsperada != null && versaoEsperada != 0) {
            throw new VersaoDesatualizadaException("Ramal", null);
        }
        if (!novo && (versaoEsperada == null || existente.get().versao() != versaoEsperada)) {
            throw new VersaoDesatualizadaException("Ramal", null);
        }
        String cifrada = null;
        if (senhaNova != null && !senhaNova.isBlank()) {
            if (senhaNova.length() > 128) {
                throw new IllegalArgumentException("A senha do ramal passa de 128 caracteres");
            }
            if (!segredos.disponivel()) {
                throw new TelefoniaIndisponivelException(
                        "O servidor está sem a chave de segredos (PERFORMA_CHAVE_SEGREDOS): não dá para gravar a senha do ramal");
            }
            cifrada = segredos.cifrar(senhaNova, "TELEFONIA.ramal." + usuarioId);
        }
        Ramal ramal;
        if (novo) {
            ramal = new Ramal(usuarioId, dados, cifrada, clock.instant(), quem, 0);
        } else {
            ramal = existente.get();
            ramal.trocarSenha(cifrada);
            ramal.atualizar(dados, quem, clock.instant());
        }
        if (repositorio.numeroEmUso(ramal.numero(), usuarioId)) {
            throw new RamalEmUsoException(ramal.numero());
        }
        return repositorio.salvar(ramal, novo);
    }

    public void remover(String usuarioId) {
        if (repositorio.buscar(usuarioId).isEmpty()) {
            throw new RamalNaoEncontradoException(usuarioId);
        }
        repositorio.remover(usuarioId);
    }

    /** Linha de quem está logado; {@link TelefoniaIndisponivelException} se a central está desligada ou sem ramal. */
    @Transactional(readOnly = true)
    public Linha minhaLinha() {
        TenantContext contexto = TenantContext.exigir();
        if (!contexto.operador()) {
            throw new TelefoniaIndisponivelException("O softphone é só do time Performa");
        }
        var credenciais = integracoes.ativa(INTEGRACAO)
                .orElseThrow(() -> new TelefoniaIndisponivelException("A telefonia ainda não foi ligada em Configurações > Telefonia"));
        Central central = Central.de(credenciais.valores());
        Ramal ramal = repositorio.buscar(contexto.usuarioId()).filter(Ramal::ativo)
                .orElseThrow(() -> new TelefoniaIndisponivelException("Você ainda não tem um ramal ativo. Peça ao administrador"));
        String senha = segredos.decifrar(ramal.senhaCifrada(), ramal.contextoDaSenha());
        return new Linha(central, ramal.numero(), ramal.usuarioSip(), ramal.nomeExibicao(), senha);
    }
}
