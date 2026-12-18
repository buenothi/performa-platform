package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

/**
 * Título a receber de um cliente. Ao nascer, a receita é reconhecida (regime de competência): Clientes a receber a
 * débito e a receita a crédito. Ao receber, o banco a débito e Clientes a crédito.
 */
public final class Cobranca {

    private final UUID id;
    private final UUID empresaId;
    private final UUID contratoId;
    private final String contratoNumero;
    private final TipoDeCobranca tipo;
    private final LocalDate competencia;
    private final String descricao;
    private final BigDecimal valor;
    private final LocalDate vencimento;
    private StatusDaCobranca status;
    private final FormaDePagamento forma;
    private Gateway gateway;
    private String idExterno;
    private String linkPagamento;
    private Instant enviadaEm;
    private String erroEnvio;
    private LocalDate recebidaEm;
    private BigDecimal valorRecebido;
    private BigDecimal tarifa;
    private String motivoCancelamento;
    private UUID lancamentoEmissaoId;
    private UUID lancamentoBaixaId;
    /** Parte do principal já recebida em baixas parciais (o título continua em aberto pelo saldo). */
    private BigDecimal valorBaixado;
    private final Instant criadoEm;
    private final String criadoPor;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    public Cobranca(UUID id, UUID empresaId, UUID contratoId, String contratoNumero, TipoDeCobranca tipo,
                    LocalDate competencia, String descricao, BigDecimal valor, LocalDate vencimento,
                    StatusDaCobranca status, FormaDePagamento forma, Gateway gateway, String idExterno,
                    String linkPagamento, Instant enviadaEm, String erroEnvio, LocalDate recebidaEm,
                    BigDecimal valorRecebido, BigDecimal tarifa, String motivoCancelamento, UUID lancamentoEmissaoId,
                    UUID lancamentoBaixaId, BigDecimal valorBaixado, Instant criadoEm, String criadoPor,
                    Instant atualizadoEm, String atualizadoPor, long versao) {
        this.id = id;
        this.empresaId = empresaId;
        this.contratoId = contratoId;
        this.contratoNumero = contratoNumero;
        this.tipo = tipo;
        this.competencia = competencia;
        this.descricao = descricao;
        this.valor = valor;
        this.vencimento = vencimento;
        this.status = status;
        this.forma = forma;
        this.gateway = gateway;
        this.idExterno = idExterno;
        this.linkPagamento = linkPagamento;
        this.enviadaEm = enviadaEm;
        this.erroEnvio = erroEnvio;
        this.recebidaEm = recebidaEm;
        this.valorRecebido = valorRecebido;
        this.tarifa = tarifa;
        this.motivoCancelamento = motivoCancelamento;
        this.lancamentoEmissaoId = lancamentoEmissaoId;
        this.lancamentoBaixaId = lancamentoBaixaId;
        this.valorBaixado = valorBaixado == null ? Dinheiro.ZERO : valorBaixado;
        this.criadoEm = criadoEm;
        this.criadoPor = criadoPor;
        this.atualizadoEm = atualizadoEm;
        this.atualizadoPor = atualizadoPor;
        this.versao = versao;
    }

    public static Cobranca nova(UUID id, UUID empresaId, UUID contratoId, String contratoNumero, TipoDeCobranca tipo,
                                LocalDate competencia, String descricao, BigDecimal valor, LocalDate vencimento,
                                FormaDePagamento forma, Gateway gateway, String autor, Instant agora) {
        Objects.requireNonNull(empresaId, "Empresa obrigatória");
        Objects.requireNonNull(tipo);
        if (vencimento == null) {
            throw new IllegalArgumentException("Vencimento obrigatório");
        }
        LocalDate comp = (competencia == null ? vencimento : competencia).withDayOfMonth(1);
        return new Cobranca(id, empresaId, contratoId, contratoNumero, tipo, comp,
                Textos.obrigatorio(descricao, "Descrição", 300), Dinheiro.positivo(valor, "Valor"), vencimento,
                StatusDaCobranca.PENDENTE, forma == null ? FormaDePagamento.INDEFINIDA : forma,
                gateway == null ? Gateway.MANUAL : gateway, null, null, null, null, null, null, null, null, null,
                null, Dinheiro.ZERO, agora, autor, agora, autor, 0);
    }

    public void registrarEmissao(UUID lancamentoId) {
        this.lancamentoEmissaoId = lancamentoId;
    }

    /** O banco de cobrança aceitou: guarda o id e o link de pagamento para o cliente. */
    public void marcarEnviada(String idExterno, String link, Instant agora) {
        this.idExterno = Objects.requireNonNull(idExterno);
        this.linkPagamento = link;
        this.enviadaEm = agora;
        this.erroEnvio = null;
        this.atualizadoEm = agora;
        this.atualizadoPor = "sistema";
    }

    public void registrarErroDeEnvio(String erro, Instant agora) {
        String e = erro == null ? "Erro desconhecido" : erro.strip();
        this.erroEnvio = e.length() > 500 ? e.substring(0, 500) : e;
        this.atualizadoEm = agora;
        this.atualizadoPor = "sistema";
    }

    /** Ainda precisa ir ao banco de cobrança. */
    public boolean aguardandoEnvio() {
        return gateway == Gateway.ASAAS && idExterno == null && status.emAberto();
    }

    /** Passou do vencimento sem pagamento: vira inadimplência. Devolve se mudou. */
    public boolean conferirVencimento(LocalDate hoje, Instant agora) {
        if (status == StatusDaCobranca.PENDENTE && vencimento.isBefore(hoje)) {
            status = StatusDaCobranca.VENCIDA;
            atualizadoEm = agora;
            atualizadoPor = "sistema";
            return true;
        }
        return false;
    }

    /**
     * Baixa do título.
     *
     * @param valorRecebido o que o cliente pagou (com juros e multa, ou com desconto)
     * @param tarifa        o que o banco de cobrança descontou (zero quando não há)
     */
    public void receber(LocalDate data, BigDecimal valorRecebido, BigDecimal tarifa, UUID lancamentoId, String autor,
                        Instant agora) {
        if (!status.emAberto()) {
            throw new IllegalStateException("A cobrança está " + status.name().toLowerCase()
                    + " e não pode ser recebida");
        }
        if (data == null) {
            throw new IllegalArgumentException("Data do recebimento obrigatória");
        }
        BigDecimal recebido = Dinheiro.positivo(valorRecebido, "Valor recebido");
        BigDecimal t = tarifa == null ? Dinheiro.ZERO : Dinheiro.naoNegativo(tarifa, "Tarifa");
        if (t.compareTo(recebido) >= 0) {
            throw new IllegalArgumentException("A tarifa precisa ser menor que o valor recebido");
        }
        this.status = StatusDaCobranca.RECEBIDA;
        this.recebidaEm = data;
        this.valorRecebido = recebido;
        this.tarifa = t;
        this.lancamentoBaixaId = lancamentoId;
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
    }

    /** O que falta receber do principal. */
    public BigDecimal saldo() {
        return valor.subtract(valorBaixado);
    }

    /**
     * Baixa parcial: entrou parte do principal e o título segue em aberto pelo saldo. Só para cobrança controlada à
     * mão: a do banco tem o valor cheio lá e seria paga de novo.
     */
    public void receberParcial(BigDecimal valorPrincipal, String autor, Instant agora) {
        if (!status.emAberto()) {
            throw new IllegalStateException("A cobrança está " + status.name().toLowerCase()
                    + " e não pode ser recebida");
        }
        if (idExterno != null) {
            throw new RegraContabilException("Esta cobrança está no banco pelo valor cheio: cancele lá antes de "
                    + "receber uma parte à mão");
        }
        BigDecimal v = Dinheiro.positivo(valorPrincipal, "Valor recebido");
        if (v.compareTo(saldo()) >= 0) {
            throw new IllegalArgumentException("Uma baixa parcial precisa ser menor que o saldo de " + saldo());
        }
        this.valorBaixado = valorBaixado.add(v);
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
    }

    /**
     * Desfaz o recebimento integral lançado por engano (o lançamento da baixa é estornado por quem chama). Volta a
     * pendente ou vencida conforme o vencimento.
     */
    public UUID desfazerRecebimento(LocalDate hoje, String autor, Instant agora) {
        if (status != StatusDaCobranca.RECEBIDA) {
            throw new IllegalStateException("Só uma cobrança recebida tem recebimento para desfazer");
        }
        if (gateway == Gateway.ASAAS && idExterno != null) {
            throw new RegraContabilException("O recebimento veio do banco de cobrança: desfaça lá (estorno do "
                    + "pagamento), não aqui");
        }
        UUID lancamento = lancamentoBaixaId;
        this.status = vencimento.isBefore(hoje) ? StatusDaCobranca.VENCIDA : StatusDaCobranca.PENDENTE;
        this.recebidaEm = null;
        this.valorRecebido = null;
        this.tarifa = null;
        this.lancamentoBaixaId = null;
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
        return lancamento;
    }

    /**
     * Perda com cliente inadimplente: o saldo sai de Clientes a receber para a despesa de perdas. Só vencida; o
     * motivo fica registrado.
     */
    public void baixarComoPerda(LocalDate data, String motivo, UUID lancamentoId, String autor, Instant agora) {
        if (status != StatusDaCobranca.VENCIDA) {
            throw new IllegalStateException("Só uma cobrança vencida pode ser baixada como perda");
        }
        this.motivoCancelamento = Textos.obrigatorio(motivo, "Motivo da perda", 500);
        this.status = StatusDaCobranca.PERDIDA;
        this.recebidaEm = data;
        this.lancamentoBaixaId = lancamentoId;
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
    }

    public void cancelar(String motivo, String autor, Instant agora) {
        if (!status.emAberto()) {
            throw new IllegalStateException("Só cobranças pendentes ou vencidas podem ser canceladas");
        }
        if (valorBaixado.signum() > 0) {
            throw new RegraContabilException("Esta cobrança já tem baixa parcial: receba o saldo ou baixe como perda");
        }
        this.motivoCancelamento = Textos.obrigatorio(motivo, "Motivo do cancelamento", 500);
        this.status = StatusDaCobranca.CANCELADA;
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
    }

    /** Dias de atraso em {@code hoje} (zero se não está vencida). */
    public long diasDeAtraso(LocalDate hoje) {
        return status == StatusDaCobranca.VENCIDA || (status == StatusDaCobranca.PENDENTE && vencimento.isBefore(hoje))
                ? Math.max(0, ChronoUnit.DAYS.between(vencimento, hoje)) : 0;
    }

    public UUID id() { return id; }
    public UUID empresaId() { return empresaId; }
    public UUID contratoId() { return contratoId; }
    public String contratoNumero() { return contratoNumero; }
    public TipoDeCobranca tipo() { return tipo; }
    public LocalDate competencia() { return competencia; }
    public String descricao() { return descricao; }
    public BigDecimal valor() { return valor; }
    public LocalDate vencimento() { return vencimento; }
    public StatusDaCobranca status() { return status; }
    public FormaDePagamento forma() { return forma; }
    public Gateway gateway() { return gateway; }
    public String idExterno() { return idExterno; }
    public String linkPagamento() { return linkPagamento; }
    public Instant enviadaEm() { return enviadaEm; }
    public String erroEnvio() { return erroEnvio; }
    public LocalDate recebidaEm() { return recebidaEm; }
    public BigDecimal valorRecebido() { return valorRecebido; }
    public BigDecimal tarifa() { return tarifa; }
    public String motivoCancelamento() { return motivoCancelamento; }
    public UUID lancamentoEmissaoId() { return lancamentoEmissaoId; }
    public UUID lancamentoBaixaId() { return lancamentoBaixaId; }
    public BigDecimal valorBaixado() { return valorBaixado; }
    public Instant criadoEm() { return criadoEm; }
    public String criadoPor() { return criadoPor; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    public long versao() { return versao; }
}
