package br.com.performacloud.platform.core.notificacoes.internal.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.time.Duration;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.notificacoes.internal.dominio.Destino;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Envio;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.EnvioNaoEncontradoException;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.EnvioRepositorio;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Mensagem;

/** A fila de envios: enfileirar, entregar com novas tentativas, histórico e reenvio. */
@Service
@Transactional
public class FilaDeEnvios {

    private static final Logger LOG = LoggerFactory.getLogger(FilaDeEnvios.class);

    private final EnvioRepositorio envios;
    private final Mensageiro mensageiro;
    private final Clock clock;

    FilaDeEnvios(EnvioRepositorio envios, Mensageiro mensageiro, Clock clock) {
        this.envios = envios;
        this.mensageiro = mensageiro;
        this.clock = clock;
    }

    /** @return quantos destinos entraram na fila (os repetidos pela chave ficam de fora) */
    public int enfileirar(String chave, String origem, List<Destino> destinos, Mensagem mensagem) {
        Instant agora = clock.instant();
        int novos = 0;
        for (Destino d : destinos) {
            if (envios.enfileirar(Envio.novo(chave, d, origem, mensagem, agora))) {
                novos++;
            }
        }
        return novos;
    }

    @Transactional(readOnly = true)
    public List<UUID> devidos(int limite) {
        return envios.devidos(clock.instant(), limite);
    }

    /** Tenta entregar um envio pendente. Uma transação por envio: a falha de um não desfaz os outros. */
    public Envio entregar(UUID id) {
        Envio e = envios.buscar(id).orElseThrow(() -> new EnvioNaoEncontradoException(id));
        if (e.status() != Envio.Status.PENDENTE) {
            return e;
        }
        try {
            mensageiro.enviar(e.destino(), e.mensagem());
            e.registrarSucesso(clock.instant());
        } catch (Mensageiro.FalhaNoEnvio f) {
            LOG.warn("Envio {} por {} falhou (tentativa {}): {}", e.id(), e.destino().canal(), e.tentativas() + 1, f.getMessage());
            e.registrarFalha(f.getMessage(), f.definitiva(), clock.instant());
        } catch (RuntimeException f) {
            LOG.warn("Envio {} por {} falhou com erro inesperado", e.id(), e.destino().canal(), f);
            e.registrarFalha("Erro inesperado: " + f.getClass().getSimpleName(), false, clock.instant());
        }
        envios.atualizar(e);
        return e;
    }

    @Transactional(readOnly = true)
    public List<Envio> recentes(Envio.Status status, int limite) {
        return envios.recentes(status, Math.max(1, Math.min(limite, 200)));
    }

    public Envio reenviar(UUID id) {
        Envio e = envios.buscar(id).orElseThrow(() -> new EnvioNaoEncontradoException(id));
        e.reenviar(clock.instant());
        envios.atualizar(e);
        return e;
    }

    /** Histórico guardado por 90 dias. */
    public int limpar() {
        return envios.apagarAntesDe(clock.instant().minus(Duration.ofDays(90)));
    }

    /** "Enviar teste" da tela: entrega na hora, sem fila, e devolve o erro do canal se houver. */
    public void testar(Destino destino, String quem) {
        mensageiro.enviar(destino, new Mensagem("Teste de alerta do Performa Service Manager",
                "Se você está lendo isto, o canal " + destino.canal().nome() + " está pronto para receber os alertas do time."
                        + (quem == null ? "" : " Teste enviado por " + quem + "."),
                null));
    }
}
