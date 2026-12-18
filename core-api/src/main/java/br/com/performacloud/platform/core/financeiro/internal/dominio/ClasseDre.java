package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Linha da Demonstração do Resultado (NBC TG 26) em que a conta de resultado entra. */
public enum ClasseDre {
    RECEITA_BRUTA("Receita operacional bruta"),
    DEDUCAO("(-) Deduções da receita bruta"),
    CUSTO("(-) Custos dos serviços prestados"),
    DESPESA_OPERACIONAL("(-) Despesas operacionais"),
    OUTRAS_RECEITAS("Outras receitas"),
    OUTRAS_DESPESAS("(-) Outras despesas"),
    RECEITA_FINANCEIRA("Receitas financeiras"),
    DESPESA_FINANCEIRA("(-) Despesas financeiras"),
    TRIBUTOS_SOBRE_LUCRO("(-) IRPJ e CSLL");

    private final String rotulo;

    ClasseDre(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}
