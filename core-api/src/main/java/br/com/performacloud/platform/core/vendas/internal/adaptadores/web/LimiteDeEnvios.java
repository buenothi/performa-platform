package br.com.performacloud.platform.core.vendas.internal.adaptadores.web;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Limite de envios do formulário público, em memória (a Core API roda numa instância só). Conta por IP numa janela
 * deslizante e, por cima, um teto geral por minuto, para um robô com muitos IPs não encher o funil.
 */
@Component
class LimiteDeEnvios {

    private static final String GERAL = "*";
    private static final Duration MINUTO = Duration.ofMinutes(1);

    private final Map<String, Deque<Instant>> envios = new ConcurrentHashMap<>();
    private final int porIp;
    private final Duration janela;
    private final int geralPorMinuto;
    private final Clock clock;
    private volatile Instant ultimaLimpeza = Instant.EPOCH;

    LimiteDeEnvios(@Value("${performa.vendas.captura.limite-por-ip:5}") int porIp,
                   @Value("${performa.vendas.captura.janela:PT10M}") Duration janela,
                   @Value("${performa.vendas.captura.limite-geral-por-minuto:60}") int geralPorMinuto,
                   Clock clock) {
        this.porIp = porIp;
        this.janela = janela;
        this.geralPorMinuto = geralPorMinuto;
        this.clock = clock;
    }

    /**
     * Registra a tentativa e diz se ela passa. Recusada, não conta (quem insiste não estende o próprio bloqueio).
     *
     * @return vazio se passa; senão, quanto falta para tentar de novo
     */
    Optional<Duration> tentar(String ip) {
        Instant agora = clock.instant();
        limparDeTempoEmTempo(agora);
        synchronized (this) {
            Deque<Instant> geral = envios.computeIfAbsent(GERAL, k -> new ArrayDeque<>());
            Deque<Instant> doIp = envios.computeIfAbsent(ip == null || ip.isBlank() ? "?" : ip, k -> new ArrayDeque<>());
            descartarAntigos(geral, agora.minus(MINUTO));
            descartarAntigos(doIp, agora.minus(janela));
            if (doIp.size() >= porIp) {
                return java.util.Optional.of(Duration.between(agora, doIp.peekFirst().plus(janela)));
            }
            if (geral.size() >= geralPorMinuto) {
                return java.util.Optional.of(Duration.between(agora, geral.peekFirst().plus(MINUTO)));
            }
            geral.addLast(agora);
            doIp.addLast(agora);
            return java.util.Optional.empty();
        }
    }

    private void limparDeTempoEmTempo(Instant agora) {
        if (Duration.between(ultimaLimpeza, agora).compareTo(janela) < 0) {
            return;
        }
        synchronized (this) {
            ultimaLimpeza = agora;
            envios.entrySet().removeIf(e -> {
                descartarAntigos(e.getValue(), agora.minus(janela));
                return e.getValue().isEmpty();
            });
        }
    }

    private static void descartarAntigos(Deque<Instant> fila, Instant antesDe) {
        while (!fila.isEmpty() && fila.peekFirst().isBefore(antesDe)) {
            fila.pollFirst();
        }
    }
}
