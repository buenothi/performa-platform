package br.com.performacloud.platform.core.vendas.internal.dominio;

/** Colunas do funil. Ganho e Perdido encerram o lead; os outros estão em aberto. */
public enum EstagioDoLead {
    NOVO("Novo"),
    EM_CONTATO("Em contato"),
    QUALIFICADO("Qualificado"),
    PROPOSTA("Proposta"),
    NEGOCIACAO("Negociação"),
    GANHO("Ganho"),
    PERDIDO("Perdido");

    private final String rotulo;

    EstagioDoLead(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }

    public boolean emAberto() {
        return this != GANHO && this != PERDIDO;
    }
}
