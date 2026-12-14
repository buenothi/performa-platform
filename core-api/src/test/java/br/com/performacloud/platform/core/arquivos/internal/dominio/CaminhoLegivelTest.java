package br.com.performacloud.platform.core.arquivos.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CaminhoLegivelTest {

    @Test
    void tiraCaracteresQueOsDestinosRecusam() {
        assertThat(CaminhoLegivel.partes("Contratos/Silva: Moraes <Adv>|ME/..PC-2026-0001.pdf", "x"))
                .containsExactly("Contratos", "Silva- Moraes -Adv--ME", "PC-2026-0001.pdf");
    }

    @Test
    void semCaminhoUsaAChave() {
        assertThat(CaminhoLegivel.partes(null, "contratos/e/c/d.pdf")).containsExactly("contratos", "e", "c", "d.pdf");
        assertThat(CaminhoLegivel.partes("  /  ", "")).containsExactly("arquivo");
    }
}
