package br.com.performacloud.platform.core.notificacoes.internal.dominio;

/**
 * Canal e, no WhatsApp, quem recebe: número com DDI e DDD (só dígitos, ex.: 5511987654321) ou, na Evolution, o id de
 * um grupo (ex.: 120363025246125486@g.us). Slack e Teams vão para o canal do webhook: {@code para} fica vazio.
 */
public record Destino(Canal canal, String para) {

    public Destino {
        if (canal == null) {
            throw new IllegalArgumentException("Informe o canal");
        }
        para = normalizar(canal, para);
    }

    public static Destino de(String canal, String para) {
        return new Destino(Canal.de(canal), para);
    }

    private static String normalizar(Canal canal, String para) {
        if (!canal.exigeDestinatario()) {
            return "";
        }
        String v = para == null ? "" : para.trim();
        if (canal == Canal.EVOLUTION && v.endsWith("@g.us")) {
            if (!v.matches("[0-9-]{5,40}@g\\.us")) {
                throw new IllegalArgumentException("Grupo do WhatsApp inválido: " + v);
            }
            return v;
        }
        String digitos = v.replaceAll("\\D", "");
        if (digitos.length() < 12 || digitos.length() > 15) {
            throw new IllegalArgumentException(
                    "WhatsApp: informe o número com DDI e DDD, ex.: 55 11 98765-4321" + (v.isEmpty() ? "" : " (recebido: " + v + ")"));
        }
        return digitos;
    }

    /** Para mostrar na tela e no histórico: número com o final mascarado. */
    public String descricao() {
        if (para.isEmpty()) {
            return canal.nome();
        }
        return canal.nome() + " " + (para.endsWith("@g.us") ? "grupo" : "+" + para.substring(0, Math.min(4, para.length())) + "…" + para.substring(para.length() - 4));
    }
}
