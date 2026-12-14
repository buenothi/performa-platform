package br.com.performacloud.platform.core.agenda.internal.dominio;

/**
 * Provedores de agenda suportados. Cada um tem um adaptador da porta {@code ClienteDeAgenda} e uma integração em
 * Configurações com as credenciais do app OAuth. Um provedor novo (ex.: CalDAV) entra aqui e ganha um adaptador.
 */
public enum Provedor {

    GOOGLE("Google Agenda", "GOOGLE_AGENDA"),
    MICROSOFT("Outlook (Microsoft)", "MICROSOFT_AGENDA");

    private final String nome;
    private final String integracao;

    Provedor(String nome, String integracao) {
        this.nome = nome;
        this.integracao = integracao;
    }

    /** Aceita {@code google}, {@code GOOGLE}, {@code microsoft}... (o caminho da URL vem em minúsculas). */
    public static Provedor de(String valor) {
        for (Provedor p : values()) {
            if (p.name().equalsIgnoreCase(valor)) {
                return p;
            }
        }
        throw new ProvedorDesconhecidoException(valor);
    }

    /** Como aparece na URL de retorno do OAuth: {@code google}, {@code microsoft}. */
    public String caminho() {
        return name().toLowerCase();
    }

    public String nome() { return nome; }

    /** Tipo da integração de Configurações que guarda o app OAuth deste provedor. */
    public String integracao() { return integracao; }
}
