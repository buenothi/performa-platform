package br.com.performacloud.platform.core.painel.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class IndicadoresDoCicloTest {

    private static final Instant AGORA = Instant.parse("2026-12-14T12:00:00Z");
    private static final Instant INICIO = AGORA.minus(Duration.ofDays(30));

    private static Instant diasAtras(double dias) {
        return AGORA.minus(Duration.ofMinutes(Math.round(dias * 24 * 60)));
    }

    @Test
    void tempoEmCadaEstagioCicloEEntradas() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        List<MudancaDeEstagio> mudancas = List.of(
                // A: 4 dias em Lead, 6 em Diagnóstico, 10 em Proposta, ativa há 2 dias (ciclo de 20 dias)
                new MudancaDeEstagio(a, null, "LEAD", diasAtras(22)),
                new MudancaDeEstagio(a, "LEAD", "DIAGNOSTICO", diasAtras(18)),
                new MudancaDeEstagio(a, "DIAGNOSTICO", "PROPOSTA", diasAtras(12)),
                new MudancaDeEstagio(a, "PROPOSTA", "ATIVO", diasAtras(2)),
                // B: 2 dias em Lead, ainda em Diagnóstico (passagem aberta não conta)
                new MudancaDeEstagio(b, null, "LEAD", diasAtras(5)),
                new MudancaDeEstagio(b, "LEAD", "DIAGNOSTICO", diasAtras(3)));

        IndicadoresDoCiclo r = IndicadoresDoCiclo.calcular(mudancas, INICIO, AGORA);

        assertThat(r.tempoMedioPorEstagio()).containsEntry("LEAD", 3.0).containsEntry("DIAGNOSTICO", 6.0)
                .containsEntry("PROPOSTA", 10.0).doesNotContainKey("ATIVO");
        assertThat(r.entradasPorEstagio()).containsEntry("LEAD", 2L).containsEntry("DIAGNOSTICO", 2L)
                .containsEntry("ATIVO", 1L);
        assertThat(r.cicloMedioDias()).isEqualTo(20.0);
        assertThat(r.ciclosConcluidos()).isEqualTo(1);
    }

    @Test
    void foraDoPeriodoNaoConta() {
        UUID a = UUID.randomUUID();
        List<MudancaDeEstagio> mudancas = List.of(
                new MudancaDeEstagio(a, null, "LEAD", diasAtras(80)),
                new MudancaDeEstagio(a, "LEAD", "ATIVO", diasAtras(40)),
                // Reativação no período não é um novo ciclo
                new MudancaDeEstagio(a, "ATIVO", "SUSPENSO", diasAtras(20)),
                new MudancaDeEstagio(a, "SUSPENSO", "ATIVO", diasAtras(10)));

        IndicadoresDoCiclo r = IndicadoresDoCiclo.calcular(mudancas, INICIO, AGORA);

        assertThat(r.entradasPorEstagio()).doesNotContainKey("LEAD").containsEntry("ATIVO", 1L)
                .containsEntry("SUSPENSO", 1L);
        assertThat(r.tempoMedioPorEstagio()).containsEntry("ATIVO", 20.0).containsEntry("SUSPENSO", 10.0)
                .doesNotContainKey("LEAD");
        assertThat(r.cicloMedioDias()).isNull();
        assertThat(r.ciclosConcluidos()).isZero();
    }
}
