package br.com.performacloud.platform.core.vendas.internal.dominio;

/** Por onde o lead chegou. Facebook e Instagram ficam separados, mesmo vindo da mesma conta de anúncios da Meta. */
public enum Canal {
    FACEBOOK,
    INSTAGRAM,
    LINKEDIN,
    WHATSAPP,
    GOOGLE,
    SITE,
    INDICACAO,
    EVENTO,
    PROSPECCAO,
    OUTRO
}
