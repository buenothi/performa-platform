package br.com.performacloud.platform.core.notificacoes.internal.dominio;

/** Por onde um alerta sai. Slack e Teams vão para o canal configurado na integração; WhatsApp precisa do número. */
public enum Canal {

    SLACK("Slack", false),
    TEAMS("Microsoft Teams", false),
    WHATSAPP_OFICIAL("WhatsApp oficial", true),
    EVOLUTION("WhatsApp (Evolution)", true);

    private final String nome;
    private final boolean exigeDestinatario;

    Canal(String nome, boolean exigeDestinatario) {
        this.nome = nome;
        this.exigeDestinatario = exigeDestinatario;
    }

    public static Canal de(String valor) {
        if (valor != null) {
            for (Canal c : values()) {
                if (c.name().equalsIgnoreCase(valor.trim())) {
                    return c;
                }
            }
        }
        throw new IllegalArgumentException("Canal desconhecido: " + valor + ". Use SLACK, TEAMS, WHATSAPP_OFICIAL ou EVOLUTION");
    }

    public String nome() { return nome; }
    public boolean exigeDestinatario() { return exigeDestinatario; }
}
