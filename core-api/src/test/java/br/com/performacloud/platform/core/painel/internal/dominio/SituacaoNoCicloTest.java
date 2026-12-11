package br.com.performacloud.platform.core.painel.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.Test;

import br.com.performacloud.platform.core.painel.internal.dominio.SituacaoNoCiclo.ComQuem;
import br.com.performacloud.platform.core.painel.internal.dominio.SituacaoNoCiclo.ProximoPasso;

class SituacaoNoCicloTest {

    private static final Instant AGORA = Instant.parse("2026-12-11T12:00:00Z");
    private static final Instant HA_10_DIAS = Instant.parse("2026-12-01T11:00:00Z");

    @Test
    void cadastroIncompletoFicaComOCliente() {
        SituacaoNoCiclo s = SituacaoNoCiclo.avaliar("DIAGNOSTICO", null, false, Set.of("FOCAL"), Set.of(), HA_10_DIAS, AGORA);
        assertThat(s.pendencias()).containsExactly("sede", "usuarios", "signatario");
        assertThat(s.comQuem()).isEqualTo(ComQuem.CLIENTE);
        assertThat(s.proximoPasso()).isEqualTo(ProximoPasso.COMPLETAR_CADASTRO);
        assertThat(s.diasParada()).isEqualTo(10);
    }

    @Test
    void contratoEnviadoEsperaOAceiteMesmoComPendencia() {
        SituacaoNoCiclo s = SituacaoNoCiclo.avaliar("PROPOSTA", 5, true, Set.of(), Set.of("AGUARDANDO_ASSINATURA"), AGORA, AGORA);
        assertThat(s.proximoPasso()).isEqualTo(ProximoPasso.ACEITE_DO_CONTRATO);
        assertThat(s.comQuem()).isEqualTo(ComQuem.CLIENTE);
        assertThat(s.diasParada()).isZero();
    }

    @Test
    void cadastroProntoFicaComOTime() {
        Set<String> papeis = Set.of("FOCAL", "SIGNATARIO");
        assertThat(SituacaoNoCiclo.avaliar("PROPOSTA", 5, true, papeis, Set.of("RASCUNHO"), AGORA, AGORA).proximoPasso())
                .isEqualTo(ProximoPasso.ENVIAR_CONTRATO);
        assertThat(SituacaoNoCiclo.avaliar("ONBOARDING", 5, true, papeis, Set.of(), AGORA, AGORA).proximoPasso())
                .isEqualTo(ProximoPasso.CRIAR_CONTRATO);
        SituacaoNoCiclo lead = SituacaoNoCiclo.avaliar("LEAD", 5, true, papeis, Set.of(), AGORA, AGORA);
        assertThat(lead.proximoPasso()).isEqualTo(ProximoPasso.AVANCAR_ESTAGIO);
        assertThat(lead.comQuem()).isEqualTo(ComQuem.TIME);
        assertThat(lead.pendencias()).isEmpty();
    }
}
