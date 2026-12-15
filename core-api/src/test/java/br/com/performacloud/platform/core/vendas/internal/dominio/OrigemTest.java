package br.com.performacloud.platform.core.vendas.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OrigemTest {

    @Test
    void canalSaiDoUtmSource() {
        assertThat(new Origem("Instagram", null, null, null).canal()).isEqualTo(Canal.INSTAGRAM);
        assertThat(new Origem("ig", null, null, null).canal()).isEqualTo(Canal.INSTAGRAM);
        assertThat(new Origem("fb", "cpc", null, null).canal()).isEqualTo(Canal.FACEBOOK);
        assertThat(new Origem("facebook_ads", null, null, null).canal()).isEqualTo(Canal.FACEBOOK);
        assertThat(new Origem("LinkedIn", null, null, null).canal()).isEqualTo(Canal.LINKEDIN);
        assertThat(new Origem("whatsapp", null, null, null).canal()).isEqualTo(Canal.WHATSAPP);
        assertThat(new Origem("google", null, null, null).canal()).isEqualTo(Canal.GOOGLE);
        assertThat(new Origem("newsletter", null, null, null).canal()).isEqualTo(Canal.OUTRO);
        assertThat(new Origem(null, null, "x", null).canal()).isEqualTo(Canal.SITE);
    }

    @Test
    void valoresDaInternetSaoLimpos() {
        assertThat(Origem.de(" ", "", null, null)).isNull();
        Origem o = new Origem("  instagram ", "bio", "c".repeat(300), null);
        assertThat(o.source()).isEqualTo("instagram");
        assertThat(o.campaign()).hasSize(150);
        assertThat(new Origem("instagram", "bio", "natal", null).resumo()).isEqualTo("instagram / bio / natal");
    }
}
