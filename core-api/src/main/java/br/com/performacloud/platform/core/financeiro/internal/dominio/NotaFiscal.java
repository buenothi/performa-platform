package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** NFS-e de uma cobrança. Nasce agendada no emissor (Asaas) e só vale quando a prefeitura autoriza. */
public final class NotaFiscal {

    private final UUID id;
    private final UUID cobrancaId;
    private final UUID empresaId;
    private StatusDaNota status;
    private final BigDecimal valor;
    private final String descricao;
    private final LocalDate competencia;
    private final Gateway gateway;
    private String idExterno;
    private String numero;
    private String codigoVerificacao;
    private String pdfUrl;
    private String xmlUrl;
    private LocalDate emitidaEm;
    private String erro;
    private String motivoCancelamento;
    private UUID lancamentoTributosId;
    private final Instant criadoEm;
    private final String criadoPor;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    public NotaFiscal(UUID id, UUID cobrancaId, UUID empresaId, StatusDaNota status, BigDecimal valor, String descricao,
                      LocalDate competencia, Gateway gateway, String idExterno, String numero, String codigoVerificacao,
                      String pdfUrl, String xmlUrl, LocalDate emitidaEm, String erro, String motivoCancelamento,
                      UUID lancamentoTributosId, Instant criadoEm, String criadoPor, Instant atualizadoEm,
                      String atualizadoPor, long versao) {
        this.id = id;
        this.cobrancaId = cobrancaId;
        this.empresaId = empresaId;
        this.status = status;
        this.valor = valor;
        this.descricao = descricao;
        this.competencia = competencia;
        this.gateway = gateway;
        this.idExterno = idExterno;
        this.numero = numero;
        this.codigoVerificacao = codigoVerificacao;
        this.pdfUrl = pdfUrl;
        this.xmlUrl = xmlUrl;
        this.emitidaEm = emitidaEm;
        this.erro = erro;
        this.motivoCancelamento = motivoCancelamento;
        this.lancamentoTributosId = lancamentoTributosId;
        this.criadoEm = criadoEm;
        this.criadoPor = criadoPor;
        this.atualizadoEm = atualizadoEm;
        this.atualizadoPor = atualizadoPor;
        this.versao = versao;
    }

    /** Nota nova de uma cobrança (ainda não enviada ao emissor). */
    public static NotaFiscal para(UUID id, Cobranca c, String descricao, Gateway gateway, String autor, Instant agora) {
        if (c.status() == StatusDaCobranca.CANCELADA) {
            throw new RegraContabilException("Cobrança cancelada não tem nota");
        }
        return new NotaFiscal(id, c.id(), c.empresaId(), StatusDaNota.AGENDADA, c.valor(),
                Textos.obrigatorio(descricao, "Descrição da nota", 1000), c.competencia(), gateway, null, null, null,
                null, null, null, null, null, null, agora, autor, agora, autor, 0);
    }

    /** O que o emissor informou (resposta do envio, consulta ou webhook). Devolve se acabou de ser autorizada. */
    public boolean atualizar(SituacaoDaNota s, Instant agora) {
        boolean autorizouAgora = s.status() == StatusDaNota.AUTORIZADA && status != StatusDaNota.AUTORIZADA;
        if (s.idExterno() != null) {
            this.idExterno = s.idExterno();
        }
        this.status = s.status();
        this.numero = s.numero() != null ? s.numero() : numero;
        this.codigoVerificacao = s.codigoVerificacao() != null ? s.codigoVerificacao() : codigoVerificacao;
        this.pdfUrl = s.pdfUrl() != null ? s.pdfUrl() : pdfUrl;
        this.xmlUrl = s.xmlUrl() != null ? s.xmlUrl() : xmlUrl;
        if (autorizouAgora && emitidaEm == null) {
            this.emitidaEm = s.emitidaEm();
        }
        this.erro = s.status() == StatusDaNota.ERRO ? corta(s.mensagem()) : null;
        this.atualizadoEm = agora;
        this.atualizadoPor = "sistema";
        return autorizouAgora;
    }

    /** O emissor recusou o envio (antes de agendar). */
    public void falhou(String mensagem, Instant agora) {
        this.status = StatusDaNota.ERRO;
        this.erro = corta(mensagem == null ? "Erro desconhecido" : mensagem);
        this.atualizadoEm = agora;
        this.atualizadoPor = "sistema";
    }

    /** Pedido de cancelamento aceito pelo emissor (a prefeitura confirma depois). */
    public void pedirCancelamento(String motivo, String autor, Instant agora) {
        if (status == StatusDaNota.CANCELADA || status == StatusDaNota.CANCELANDO) {
            throw new IllegalStateException("A nota já está cancelada ou em cancelamento");
        }
        this.motivoCancelamento = Textos.obrigatorio(motivo, "Motivo do cancelamento", 500);
        // Sem id no emissor, ou com erro lá, não há nota válida na prefeitura: cancela só aqui.
        this.status = idExterno == null || status == StatusDaNota.ERRO ? StatusDaNota.CANCELADA
                : StatusDaNota.CANCELANDO;
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
    }

    public void registrarProvisao(UUID lancamentoId) {
        this.lancamentoTributosId = lancamentoId;
    }

    private static String corta(String s) {
        return s == null ? null : s.length() > 1000 ? s.substring(0, 1000) : s;
    }

    /**
     * Situação no emissor.
     *
     * @param emitidaEm data de autorização (ou de hoje, se o emissor não informar)
     */
    public record SituacaoDaNota(String idExterno, StatusDaNota status, String numero, String codigoVerificacao,
                                 String pdfUrl, String xmlUrl, LocalDate emitidaEm, String mensagem) {
    }

    public UUID id() { return id; }
    public UUID cobrancaId() { return cobrancaId; }
    public UUID empresaId() { return empresaId; }
    public StatusDaNota status() { return status; }
    public BigDecimal valor() { return valor; }
    public String descricao() { return descricao; }
    public LocalDate competencia() { return competencia; }
    public Gateway gateway() { return gateway; }
    public String idExterno() { return idExterno; }
    public String numero() { return numero; }
    public String codigoVerificacao() { return codigoVerificacao; }
    public String pdfUrl() { return pdfUrl; }
    public String xmlUrl() { return xmlUrl; }
    public LocalDate emitidaEm() { return emitidaEm; }
    public String erro() { return erro; }
    public String motivoCancelamento() { return motivoCancelamento; }
    public UUID lancamentoTributosId() { return lancamentoTributosId; }
    public Instant criadoEm() { return criadoEm; }
    public String criadoPor() { return criadoPor; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    public long versao() { return versao; }
}
