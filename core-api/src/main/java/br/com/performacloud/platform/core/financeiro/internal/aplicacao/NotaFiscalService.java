package br.com.performacloud.platform.core.financeiro.internal.aplicacao;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfse;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfse.MomentoDaNota;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfseRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Lancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NaoEncontradoException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal.SituacaoDaNota;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscalRepositorio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.OrigemDoLancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PapelDaConta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Partida;
import br.com.performacloud.platform.core.financeiro.internal.dominio.RegraContabilException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaNota;

/**
 * Notas fiscais de serviço: o estado aqui e o que entra no livro (provisão dos tributos na nota autorizada, estorno
 * na cancelada). As chamadas ao emissor ficam na {@link RotinaDeCobranca}, fora de transação.
 */
@Service
@Transactional
public class NotaFiscalService {

    /** Até quantas notas a rotina agenda por rodada (o resto vai na próxima). */
    private static final int LOTE = 200;

    private final NotaFiscalRepositorio notas;
    private final ConfiguracaoNfseRepositorio configuracao;
    private final CobrancaService cobrancas;
    private final EscrituracaoService escrituracao;
    private final PlanoDeContasService plano;
    private final Empresas empresas;
    private final Clock clock;

    NotaFiscalService(NotaFiscalRepositorio notas, ConfiguracaoNfseRepositorio configuracao, CobrancaService cobrancas,
                      EscrituracaoService escrituracao, PlanoDeContasService plano, Empresas empresas, Clock clock) {
        this.notas = notas;
        this.configuracao = configuracao;
        this.cobrancas = cobrancas;
        this.escrituracao = escrituracao;
        this.plano = plano;
        this.empresas = empresas;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- configuração

    @Transactional(readOnly = true)
    public ConfiguracaoNfse configuracao() {
        return configuracao.carregar();
    }

    public ConfiguracaoNfse salvarConfiguracao(ConfiguracaoNfse nova, String autor) {
        return configuracao.salvar(nova, autor);
    }

    // ---------------------------------------------------------------- consulta

    @Transactional(readOnly = true)
    public NotaFiscal buscar(UUID id) {
        return notas.buscar(id).orElseThrow(() -> new NaoEncontradoException("Nota fiscal " + id + " não encontrada"));
    }

    @Transactional(readOnly = true)
    public List<NotaFiscal> listar(StatusDaNota status, UUID empresaId, LocalDate de, LocalDate ate) {
        return notas.listar(new NotaFiscalRepositorio.Filtro(status, empresaId, de, ate, 2000));
    }

    @Transactional(readOnly = true)
    public Map<UUID, NotaFiscal> dasCobrancas(Collection<UUID> cobrancaIds) {
        return notas.dasCobrancas(cobrancaIds);
    }

    @Transactional(readOnly = true)
    public Optional<NotaFiscal> porIdExterno(Gateway gateway, String idExterno) {
        return notas.porIdExterno(gateway, idExterno);
    }

    @Transactional(readOnly = true)
    public List<NotaFiscal> emAndamento() {
        return notas.emAndamento();
    }

    /** Cobranças que a regra manda ter nota e ainda não têm. Vazio se a emissão automática está desligada. */
    @Transactional(readOnly = true)
    public List<UUID> pendentesDeEmissao() {
        ConfiguracaoNfse c = configuracao.carregar();
        if (!c.ativa() || c.emitirQuando() == MomentoDaNota.MANUAL) {
            return List.of();
        }
        return notas.cobrancasSemNota(c.emitirDesde(), c.emitirQuando() == MomentoDaNota.RECEBIMENTO, LOTE);
    }

    /** A cobrança já está no momento em que a regra manda emitir (para o aviso do banco emitir na hora). */
    @Transactional(readOnly = true)
    public boolean deveEmitirAgora(UUID cobrancaId) {
        ConfiguracaoNfse c = configuracao.carregar();
        if (!c.ativa() || c.emitirQuando() == MomentoDaNota.MANUAL) {
            return false;
        }
        Cobranca cobranca = cobrancas.buscar(cobrancaId);
        return !cobranca.competencia().isBefore(c.emitirDesde()) && notas.daCobranca(cobrancaId).isEmpty()
                && (c.emitirQuando() == MomentoDaNota.EMISSAO ? cobranca.status() != StatusDaCobranca.CANCELADA
                        && cobranca.status() != StatusDaCobranca.PERDIDA
                        : cobranca.status() == StatusDaCobranca.RECEBIDA);
    }

    // ---------------------------------------------------------------- emissão

    /**
     * Prepara a nota da cobrança para ir ao emissor: cria uma nova ou reaproveita a que deu erro.
     *
     * @throws RegraContabilException se a cobrança já tem nota agendada ou autorizada
     */
    public NotaFiscal preparar(UUID cobrancaId, Gateway emissor, String autor) {
        ConfiguracaoNfse config = configuracao.carregar();
        if (config.servicoMunicipalId() == null && config.servicoMunicipalCodigo() == null) {
            throw new RegraContabilException("Configure o serviço da nota (Receitas > Regras da NFS-e) antes de emitir");
        }
        Cobranca c = cobrancas.buscar(cobrancaId);
        if (c.status() == StatusDaCobranca.CANCELADA) {
            throw new RegraContabilException("Cobrança cancelada não tem nota");
        }
        Optional<NotaFiscal> atual = notas.daCobranca(cobrancaId);
        if (atual.isPresent()) {
            NotaFiscal n = atual.get();
            // Com erro, ou agendada aqui sem resposta do emissor há mais de 10 minutos (envio interrompido).
            if (n.status() == StatusDaNota.ERRO || n.status() == StatusDaNota.AGENDADA && n.idExterno() == null
                    && n.atualizadoEm().isBefore(clock.instant().minus(Duration.ofMinutes(10)))) {
                return n;
            }
            throw new RegraContabilException("Esta cobrança já tem nota (" + atual.get().status().name().toLowerCase()
                    + "). Para emitir outra, cancele a atual");
        }
        String empresa = empresas.razoesSociais(List.of(c.empresaId())).get(c.empresaId());
        String descricao = config.descricaoPara(c.descricao(), c.competencia(), c.contratoNumero(), empresa);
        Instant agora = clock.instant();
        return notas.salvar(NotaFiscal.para(Ids.novo(agora), c, descricao, emissor, autor, agora), true);
    }

    /** O emissor respondeu (envio, consulta ou webhook). */
    public NotaFiscal registrarSituacao(UUID notaId, SituacaoDaNota situacao) {
        NotaFiscal n = buscar(notaId);
        StatusDaNota antes = n.status();
        boolean autorizou = n.atualizar(situacao, clock.instant());
        if (autorizou && n.lancamentoTributosId() == null) {
            provisionar(n);
        }
        if (n.status() == StatusDaNota.CANCELADA && antes != StatusDaNota.CANCELADA) {
            estornarProvisao(n);
        }
        return notas.salvar(n, false);
    }

    public NotaFiscal registrarFalha(UUID notaId, String mensagem) {
        NotaFiscal n = buscar(notaId);
        n.falhou(mensagem, clock.instant());
        return notas.salvar(n, false);
    }

    /** O pedido de cancelamento foi aceito pelo emissor (ou a nota nem chegou lá). */
    public NotaFiscal pedirCancelamento(UUID notaId, String motivo, String autor) {
        NotaFiscal n = buscar(notaId);
        n.pedirCancelamento(motivo, autor, clock.instant());
        if (n.status() == StatusDaNota.CANCELADA) {
            estornarProvisao(n);
        }
        return notas.salvar(n, false);
    }

    /** Provisão dos tributos da nota: dedução da receita (D) contra tributos a recolher (C). */
    private void provisionar(NotaFiscal n) {
        ConfiguracaoNfse config = configuracao.carregar();
        var valor = config.provisao(n.valor());
        if (valor.signum() <= 0) {
            return;
        }
        LocalDate data = escrituracao.dataAberta(n.competencia());
        Lancamento l = escrituracao.lancar(data, "Tributos da NFS-e " + (n.numero() == null ? "" : "nº " + n.numero()
                + " ") + "- " + n.descricao(), n.numero(), OrigemDoLancamento.FATURAMENTO, n.id(),
                List.of(Partida.debito(plano.doPapel(PapelDaConta.TRIBUTOS_SOBRE_RECEITA).id(), valor),
                        Partida.credito(plano.doPapel(PapelDaConta.TRIBUTOS_A_RECOLHER).id(), valor)), "sistema");
        n.registrarProvisao(l.id());
    }

    private void estornarProvisao(NotaFiscal n) {
        if (n.lancamentoTributosId() != null && escrituracao.buscar(n.lancamentoTributosId()).estornadoPor() == null) {
            escrituracao.estornar(n.lancamentoTributosId(), CalendarioDeFaturamento.hoje(clock),
                    "nota fiscal cancelada", "sistema");
        }
    }
}
