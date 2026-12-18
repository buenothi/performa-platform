package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Conta a pagar. Registrar reconhece a despesa (ou o bem, se a conta for do Ativo) contra Fornecedores a pagar; pagar
 * baixa Fornecedores contra o banco.
 */
public final class Despesa {

    private final UUID id;
    private final String descricao;
    private final String fornecedor;
    private final String documento;
    private final UUID contaId;
    private final LocalDate competencia;
    private final LocalDate vencimento;
    private final BigDecimal valor;
    private StatusDaDespesa status;
    private LocalDate pagaEm;
    private UUID contaPagamentoId;
    private final String observacoes;
    private UUID lancamentoRegistroId;
    private UUID lancamentoPagamentoId;
    private final Instant criadoEm;
    private final String criadoPor;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    public Despesa(UUID id, String descricao, String fornecedor, String documento, UUID contaId,
                   LocalDate competencia, LocalDate vencimento, BigDecimal valor, StatusDaDespesa status,
                   LocalDate pagaEm, UUID contaPagamentoId, String observacoes, UUID lancamentoRegistroId,
                   UUID lancamentoPagamentoId, Instant criadoEm, String criadoPor, Instant atualizadoEm,
                   String atualizadoPor, long versao) {
        this.id = id;
        this.descricao = descricao;
        this.fornecedor = fornecedor;
        this.documento = documento;
        this.contaId = contaId;
        this.competencia = competencia;
        this.vencimento = vencimento;
        this.valor = valor;
        this.status = status;
        this.pagaEm = pagaEm;
        this.contaPagamentoId = contaPagamentoId;
        this.observacoes = observacoes;
        this.lancamentoRegistroId = lancamentoRegistroId;
        this.lancamentoPagamentoId = lancamentoPagamentoId;
        this.criadoEm = criadoEm;
        this.criadoPor = criadoPor;
        this.atualizadoEm = atualizadoEm;
        this.atualizadoPor = atualizadoPor;
        this.versao = versao;
    }

    public record Dados(String descricao, String fornecedor, String documento, UUID contaId, LocalDate competencia,
                        LocalDate vencimento, BigDecimal valor, String observacoes) {
    }

    public static Despesa nova(UUID id, Dados d, String autor, Instant agora) {
        if (d.contaId() == null) {
            throw new IllegalArgumentException("Conta da despesa obrigatória");
        }
        if (d.vencimento() == null) {
            throw new IllegalArgumentException("Vencimento obrigatório");
        }
        LocalDate competencia = d.competencia() == null ? d.vencimento() : d.competencia();
        return new Despesa(id, Textos.obrigatorio(d.descricao(), "Descrição", 300),
                Textos.opcional(d.fornecedor(), "Fornecedor", 200), Textos.opcional(d.documento(), "Documento", 60),
                d.contaId(), competencia, d.vencimento(), Dinheiro.positivo(d.valor(), "Valor"),
                StatusDaDespesa.PENDENTE, null, null, Textos.opcional(d.observacoes(), "Observações", 1000), null,
                null, agora, autor, agora, autor, 0);
    }

    public void registrarLancamento(UUID lancamentoId) {
        this.lancamentoRegistroId = lancamentoId;
    }

    public void pagar(LocalDate data, UUID contaPagamentoId, UUID lancamentoId, String autor, Instant agora) {
        if (status != StatusDaDespesa.PENDENTE) {
            throw new IllegalStateException("Só despesas pendentes podem ser pagas");
        }
        if (data == null) {
            throw new IllegalArgumentException("Data do pagamento obrigatória");
        }
        this.status = StatusDaDespesa.PAGA;
        this.pagaEm = data;
        this.contaPagamentoId = contaPagamentoId;
        this.lancamentoPagamentoId = lancamentoId;
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
    }

    /** Desfaz um pagamento lançado por engano: volta a pendente. Devolve o lançamento a estornar. */
    public UUID desfazerPagamento(String autor, Instant agora) {
        if (status != StatusDaDespesa.PAGA) {
            throw new IllegalStateException("Só uma despesa paga tem pagamento para desfazer");
        }
        UUID lancamento = lancamentoPagamentoId;
        this.status = StatusDaDespesa.PENDENTE;
        this.pagaEm = null;
        this.contaPagamentoId = null;
        this.lancamentoPagamentoId = null;
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
        return lancamento;
    }

    public void cancelar(String autor, Instant agora) {
        if (status != StatusDaDespesa.PENDENTE) {
            throw new IllegalStateException("Só despesas pendentes podem ser canceladas; para uma paga, estorne o pagamento");
        }
        this.status = StatusDaDespesa.CANCELADA;
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
    }

    public UUID id() { return id; }
    public String descricao() { return descricao; }
    public String fornecedor() { return fornecedor; }
    public String documento() { return documento; }
    public UUID contaId() { return contaId; }
    public LocalDate competencia() { return competencia; }
    public LocalDate vencimento() { return vencimento; }
    public BigDecimal valor() { return valor; }
    public StatusDaDespesa status() { return status; }
    public LocalDate pagaEm() { return pagaEm; }
    public UUID contaPagamentoId() { return contaPagamentoId; }
    public String observacoes() { return observacoes; }
    public UUID lancamentoRegistroId() { return lancamentoRegistroId; }
    public UUID lancamentoPagamentoId() { return lancamentoPagamentoId; }
    public Instant criadoEm() { return criadoEm; }
    public String criadoPor() { return criadoPor; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    public long versao() { return versao; }
}
