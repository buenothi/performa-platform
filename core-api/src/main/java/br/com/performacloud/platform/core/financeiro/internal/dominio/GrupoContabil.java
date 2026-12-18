package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Os grupos do plano de contas. O Patrimônio Líquido fica sob o código 2 (Passivo), como no balanço. */
public enum GrupoContabil {
    ATIVO("Ativo", Natureza.DEVEDORA),
    PASSIVO("Passivo", Natureza.CREDORA),
    PATRIMONIO_LIQUIDO("Patrimônio líquido", Natureza.CREDORA),
    RECEITA("Receitas", Natureza.CREDORA),
    DESPESA("Custos e despesas", Natureza.DEVEDORA);

    private final String rotulo;
    private final Natureza natureza;

    GrupoContabil(String rotulo, Natureza natureza) {
        this.rotulo = rotulo;
        this.natureza = natureza;
    }

    public String rotulo() {
        return rotulo;
    }

    /** Natureza padrão do saldo das contas do grupo. Contas redutoras (ex.: depreciação) têm a oposta. */
    public Natureza natureza() {
        return natureza;
    }

    /** Contas de resultado (receitas e despesas) vão para a DRE; as patrimoniais, para o balanço. */
    public boolean resultado() {
        return this == RECEITA || this == DESPESA;
    }
}
