package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Conta do plano de contas. O código mostra a hierarquia (1.1.1.02 é filha de 1.1.1). Código, grupo, tipo e conta-pai
 * não mudam depois de criada: os relatórios antigos dependem deles. Nome, descrição, classificação na DRE e no fluxo
 * de caixa e se está ativa podem mudar.
 */
public final class Conta {

    private static final Pattern CODIGO = Pattern.compile("[0-9]+(\\.[0-9]+)*");

    private final UUID id;
    private final String codigo;
    private String nome;
    private final GrupoContabil grupo;
    private final TipoDeConta tipo;
    private final Natureza natureza;
    private final UUID contaPaiId;
    private PapelDaConta papel;
    private boolean disponibilidade;
    private ClasseDre classeDre;
    private AtividadeDoFluxo atividadeFluxo;
    private String descricao;
    private boolean ativa;
    private final Instant criadoEm;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    public Conta(UUID id, String codigo, String nome, GrupoContabil grupo, TipoDeConta tipo, Natureza natureza,
                 UUID contaPaiId, PapelDaConta papel, boolean disponibilidade, ClasseDre classeDre,
                 AtividadeDoFluxo atividadeFluxo, String descricao, boolean ativa, Instant criadoEm,
                 Instant atualizadoEm, String atualizadoPor, long versao) {
        this.id = Objects.requireNonNull(id);
        this.codigo = codigo;
        this.nome = nome;
        this.grupo = grupo;
        this.tipo = tipo;
        this.natureza = natureza;
        this.contaPaiId = contaPaiId;
        this.papel = papel;
        this.disponibilidade = disponibilidade;
        this.classeDre = classeDre;
        this.atividadeFluxo = atividadeFluxo;
        this.descricao = descricao;
        this.ativa = ativa;
        this.criadoEm = criadoEm;
        this.atualizadoEm = atualizadoEm;
        this.atualizadoPor = atualizadoPor;
        this.versao = versao;
    }

    /** O que se informa ao criar ou editar uma conta. Natureza nula = a do grupo. */
    public record Dados(String nome, Natureza natureza, boolean disponibilidade, ClasseDre classeDre,
                        AtividadeDoFluxo atividadeFluxo, String descricao) {
    }

    /**
     * Nova conta sob {@code pai}. O código precisa começar pelo da mãe seguido de ponto (1.1.1 → 1.1.1.05). A filha
     * herda o grupo; a mãe precisa ser sintética.
     */
    public static Conta nova(UUID id, Conta pai, String codigo, TipoDeConta tipo, Dados dados, String autor,
                             Instant agora) {
        Objects.requireNonNull(pai, "Conta-pai obrigatória: os grupos de primeiro nível são fixos");
        String cod = codigo == null ? "" : codigo.strip();
        if (!CODIGO.matcher(cod).matches() || cod.length() > 30) {
            throw new IllegalArgumentException("Código inválido: use números separados por ponto (ex.: 1.1.1.05)");
        }
        if (!cod.startsWith(pai.codigo + ".") || cod.substring(pai.codigo.length() + 1).contains(".")) {
            throw new IllegalArgumentException("O código de uma conta sob " + pai.codigo + " deve ser " + pai.codigo
                    + ".<número>");
        }
        if (pai.tipo != TipoDeConta.SINTETICA) {
            throw new RegraContabilException("A conta " + pai.codigo + " é analítica e não pode ter subcontas");
        }
        if (tipo == null) {
            throw new IllegalArgumentException("Tipo da conta obrigatório (sintética ou analítica)");
        }
        GrupoContabil grupo = pai.grupo;
        Natureza natureza = dados.natureza() == null ? pai.natureza : dados.natureza();
        Conta c = new Conta(id, cod, null, grupo, tipo, natureza, pai.id, null, false, null, null, null, true,
                agora, agora, autor, 0);
        c.aplicar(dados, pai);
        return c;
    }

    /** Edita o que pode mudar. A natureza não muda depois de criada. */
    public void atualizar(Dados dados, Conta pai, String autor, Instant agora) {
        aplicar(dados, pai);
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
    }

    private void aplicar(Dados dados, Conta pai) {
        this.nome = Textos.obrigatorio(dados.nome(), "Nome da conta", 150);
        this.descricao = Textos.opcional(dados.descricao(), "Descrição", 500);
        if (dados.disponibilidade() && grupo != GrupoContabil.ATIVO) {
            throw new RegraContabilException("Só contas do Ativo podem ser disponibilidades (caixa e bancos)");
        }
        this.disponibilidade = dados.disponibilidade() || (pai != null && pai.disponibilidade);
        if (dados.classeDre() != null && !grupo.resultado()) {
            throw new RegraContabilException("Só contas de receita e despesa entram na DRE");
        }
        this.classeDre = dados.classeDre();
        this.atividadeFluxo = dados.atividadeFluxo();
    }

    public void ativar(boolean ativa, String autor, Instant agora) {
        if (!ativa && papel != null) {
            throw new RegraContabilException("A conta " + codigo + " é usada pela automação (" + papel
                    + "); passe esse papel para outra conta antes de desativá-la");
        }
        this.ativa = ativa;
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
    }

    /** Passa a fazer o papel na automação (a conta que fazia antes perde o papel, no serviço). */
    public void assumirPapel(PapelDaConta papel, String autor, Instant agora) {
        if (papel != null && (tipo != TipoDeConta.ANALITICA || !ativa)) {
            throw new RegraContabilException("Só uma conta analítica ativa pode ser usada pela automação");
        }
        this.papel = papel;
        this.atualizadoEm = agora;
        this.atualizadoPor = autor;
    }

    /** Pode receber partidas: analítica e ativa. */
    public void exigirLancavel() {
        if (tipo != TipoDeConta.ANALITICA) {
            throw new RegraContabilException("A conta " + codigo + " - " + nome
                    + " é sintética: lance numa das subcontas analíticas");
        }
        if (!ativa) {
            throw new RegraContabilException("A conta " + codigo + " - " + nome + " está desativada");
        }
    }

    /** Nível na hierarquia: 1 para "1", 4 para "1.1.1.02". */
    public int nivel() {
        return codigo.split("\\.").length;
    }

    public UUID id() { return id; }
    public String codigo() { return codigo; }
    public String nome() { return nome; }
    public GrupoContabil grupo() { return grupo; }
    public TipoDeConta tipo() { return tipo; }
    public Natureza natureza() { return natureza; }
    public UUID contaPaiId() { return contaPaiId; }
    public PapelDaConta papel() { return papel; }
    public boolean disponibilidade() { return disponibilidade; }
    public ClasseDre classeDre() { return classeDre; }
    public AtividadeDoFluxo atividadeFluxo() { return atividadeFluxo; }
    public String descricao() { return descricao; }
    public boolean ativa() { return ativa; }
    public Instant criadoEm() { return criadoEm; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    public long versao() { return versao; }

    public String rotulo() {
        return codigo + " - " + nome;
    }
}
