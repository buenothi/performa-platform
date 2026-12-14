package br.com.performacloud.platform.core.notificacoes.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

class NotificacoesDominioTest {

    private static final Instant AGORA = Instant.parse("2026-12-14T11:00:00Z");

    @Test
    void destinoNormalizaNumeroEIgnoraParaNoSlack() {
        assertThat(Destino.de("whatsapp_oficial", "+55 (11) 98765-4321").para()).isEqualTo("5511987654321");
        assertThat(Destino.de("EVOLUTION", "120363025246125486@g.us").para()).isEqualTo("120363025246125486@g.us");
        assertThat(Destino.de("SLACK", "qualquer coisa").para()).isEmpty();
        assertThat(Destino.de("WHATSAPP_OFICIAL", "5511987654321").descricao()).isEqualTo("WhatsApp oficial +5511…4321");
        assertThatThrownBy(() -> Destino.de("EVOLUTION", "11 98765")).hasMessageContaining("DDI e DDD");
        assertThatThrownBy(() -> Destino.de("EMAIL", "x")).hasMessageContaining("Canal desconhecido");
    }

    @Test
    void falhaTemporariaEsperaCadaVezMaisEDesisteNaQuinta() {
        Envio e = Envio.novo("k", Destino.de("SLACK", null), "TESTE", new Mensagem("Oi", "texto", null), AGORA);
        e.registrarFalha("503", false, AGORA);
        assertThat(e.status()).isEqualTo(Envio.Status.PENDENTE);
        assertThat(e.proximaTentativa()).isEqualTo(AGORA.plus(Duration.ofMinutes(1)));
        e.registrarFalha("503", false, AGORA);
        assertThat(e.proximaTentativa()).isEqualTo(AGORA.plus(Duration.ofMinutes(5)));
        e.registrarFalha("503", false, AGORA);
        e.registrarFalha("503", false, AGORA);
        assertThat(e.proximaTentativa()).isEqualTo(AGORA.plus(Duration.ofHours(2)));
        e.registrarFalha("503", false, AGORA);
        assertThat(e.status()).isEqualTo(Envio.Status.FALHOU);
        assertThat(e.tentativas()).isEqualTo(5);

        e.reenviar(AGORA);
        assertThat(e.status()).isEqualTo(Envio.Status.PENDENTE);
        assertThat(e.tentativas()).isZero();
    }

    @Test
    void falhaDefinitivaParaNaHora() {
        Envio e = Envio.novo("k", Destino.de("TEAMS", null), "TESTE", new Mensagem("Oi", "", null), AGORA);
        e.registrarFalha("401", true, AGORA);
        assertThat(e.status()).isEqualTo(Envio.Status.FALHOU);
        assertThatThrownBy(() -> e.registrarSucesso(AGORA)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void regraLigadaPrecisaDeDestinoEDiasNoLimite() {
        RegraDeAlerta r = RegraDeAlerta.nova(TipoDeAlerta.EMPRESA_PARADA);
        assertThat(r.dias()).isEqualTo(14);
        assertThatThrownBy(() -> r.alterar(true, 14, List.of(), "u", AGORA)).hasMessageContaining("pelo menos um destino");
        assertThatThrownBy(() -> r.alterar(false, 0, List.of(), "u", AGORA)).hasMessageContaining("1 a 90");
        r.alterar(true, 7, List.of(Destino.de("SLACK", null), Destino.de("SLACK", null)), "u", AGORA);
        assertThat(r.destinos()).hasSize(1);
        assertThat(r.dias()).isEqualTo(7);
        assertThat(RegraDeAlerta.nova(TipoDeAlerta.CONTRATO_ACEITO).dias()).isNull();
    }

    @Test
    void lembreteSoNoFuturoEAteUmAno() {
        Destino slack = Destino.de("SLACK", null);
        assertThatThrownBy(() -> Lembrete.novo(null, "Ligar", AGORA.minusSeconds(60), slack, "u", "Ana", AGORA))
                .hasMessageContaining("futuro");
        assertThatThrownBy(() -> Lembrete.novo(null, "Ligar", AGORA.plus(Duration.ofDays(400)), slack, "u", "Ana", AGORA))
                .hasMessageContaining("um ano");
        assertThatThrownBy(() -> Lembrete.novo(null, "  ", AGORA.plusSeconds(3600), slack, "u", "Ana", AGORA))
                .hasMessageContaining("Escreva");
        Lembrete l = Lembrete.novo(null, " Ligar para a Ana ", AGORA.plusSeconds(3600), slack, "u", "Ana", AGORA);
        assertThat(l.texto()).isEqualTo("Ligar para a Ana");
        l.cancelar();
        assertThatThrownBy(l::cancelar).hasMessageContaining("cancelado");
    }
}
