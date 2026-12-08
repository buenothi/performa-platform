package br.com.performacloud.platform.core.contratos.internal.dominio;

public enum IndiceReajuste {
    IPCA("IPCA"),
    IGPM("IGP-M");

    private final String rotulo;

    IndiceReajuste(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}
