package br.com.performacloud.platform.core.financeiro.internal.dominio;

/** Atividade da Demonstração dos Fluxos de Caixa (NBC TG 03) a que a contrapartida do dinheiro pertence. */
public enum AtividadeDoFluxo {
    OPERACIONAL("Atividades operacionais"),
    INVESTIMENTO("Atividades de investimento"),
    FINANCIAMENTO("Atividades de financiamento");

    private final String rotulo;

    AtividadeDoFluxo(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}
