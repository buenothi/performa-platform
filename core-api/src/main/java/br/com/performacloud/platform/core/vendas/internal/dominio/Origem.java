package br.com.performacloud.platform.core.vendas.internal.dominio;

import java.util.Locale;

/**
 * De onde o lead veio, pelos parâmetros UTM do link (bio do Instagram, anúncio, post do LinkedIn). Vem da internet,
 * então nada aqui recusa o lead: valores longos são cortados e os vazios viram nulos.
 *
 * @param source  {@code utm_source}: a rede ou o site (instagram, facebook, linkedin, google...)
 * @param medium  {@code utm_medium}: o tipo de tráfego (bio, cpc, post, stories...)
 * @param campaign {@code utm_campaign}: a campanha, que também vira a campanha do lead
 * @param content {@code utm_content}: o criativo ou a variação do anúncio
 */
public record Origem(String source, String medium, String campaign, String content) {

    public Origem {
        source = limpar(source, 100);
        medium = limpar(medium, 100);
        campaign = limpar(campaign, 150);
        content = limpar(content, 150);
    }

    /** Nulo quando nenhum parâmetro veio. */
    public static Origem de(String source, String medium, String campaign, String content) {
        Origem o = new Origem(source, medium, campaign, content);
        return o.vazia() ? null : o;
    }

    public boolean vazia() {
        return source == null && medium == null && campaign == null && content == null;
    }

    /**
     * Canal do funil a partir do {@code utm_source}. Sem source, o lead veio direto pela página (site); um source
     * que não é de nenhuma rede conhecida fica como Outro, e o valor original continua guardado.
     */
    public Canal canal() {
        if (source == null) {
            return Canal.SITE;
        }
        String s = source.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return switch (s) {
            case "facebook", "fb", "meta", "messenger" -> Canal.FACEBOOK;
            case "instagram", "ig", "insta" -> Canal.INSTAGRAM;
            case "linkedin", "lnkd", "li" -> Canal.LINKEDIN;
            case "whatsapp", "wa", "zap" -> Canal.WHATSAPP;
            case "google", "gads", "googleads", "youtube", "yt" -> Canal.GOOGLE;
            case "site", "web", "direto", "direct", "performacloud" -> Canal.SITE;
            case "indicacao", "indicao", "referral" -> Canal.INDICACAO;
            case "evento", "event" -> Canal.EVENTO;
            default -> s.startsWith("facebook") ? Canal.FACEBOOK
                    : s.startsWith("instagram") ? Canal.INSTAGRAM
                    : s.startsWith("linkedin") ? Canal.LINKEDIN
                    : Canal.OUTRO;
        };
    }

    /** "instagram / bio / black-friday", para a linha do tempo. */
    public String resumo() {
        StringBuilder sb = new StringBuilder();
        for (String parte : new String[] {source, medium, campaign, content}) {
            if (parte != null) {
                sb.append(sb.isEmpty() ? "" : " / ").append(parte);
            }
        }
        return sb.toString();
    }

    private static String limpar(String valor, int maximo) {
        if (valor == null) {
            return null;
        }
        String v = valor.strip().replaceAll("\\p{Cntrl}", "");
        if (v.isEmpty()) {
            return null;
        }
        return v.length() > maximo ? v.substring(0, maximo) : v;
    }
}
