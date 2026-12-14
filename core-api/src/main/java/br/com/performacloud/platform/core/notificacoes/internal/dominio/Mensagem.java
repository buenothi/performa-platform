package br.com.performacloud.platform.core.notificacoes.internal.dominio;

/**
 * O que um alerta diz, sem formatação de canal: cada adaptador monta o seu formato (blocos do Slack, cartão do
 * Teams, modelo do WhatsApp).
 *
 * @param link endereço no Service Manager para abrir o assunto (opcional)
 */
public record Mensagem(String titulo, String texto, String link) {

    public Mensagem {
        titulo = cortar(titulo, 200);
        texto = cortar(texto, 2000);
        link = link == null || link.isBlank() ? null : link.trim();
        if (titulo.isEmpty()) {
            throw new IllegalArgumentException("Mensagem sem título");
        }
    }

    private static String cortar(String v, int max) {
        String t = v == null ? "" : v.strip();
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }
}
