package br.com.performacloud.platform.core.notificacoes.internal.adaptadores.agendamento;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.AlertasService;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.FilaDeEnvios;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.LembreteService;

/**
 * Relógio das notificações, rodando como "sistema" no tenant da Performa: a cada 30 s dispara os lembretes vencidos e
 * entrega a fila; todo dia às 8h faz as verificações diárias e limpa o histórico antigo.
 * {@code performa.notificacoes.agendamento=false} desliga (testes).
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "performa.notificacoes.agendamento", havingValue = "true", matchIfMissing = true)
class AgendaDeNotificacoes {

    private static final Logger LOG = LoggerFactory.getLogger(AgendaDeNotificacoes.class);
    private static final TenantContext SISTEMA = new TenantContext(new UUID(0, 0), TipoTenant.OPERADOR, "sistema");

    private final FilaDeEnvios fila;
    private final LembreteService lembretes;
    private final AlertasService alertas;

    AgendaDeNotificacoes(FilaDeEnvios fila, LembreteService lembretes, AlertasService alertas) {
        this.fila = fila;
        this.lembretes = lembretes;
        this.alertas = alertas;
    }

    @Scheduled(fixedDelayString = "${performa.notificacoes.fila-intervalo:PT30S}", initialDelayString = "PT20S")
    void entregar() {
        SISTEMA.executar(() -> {
            lembretes.dispararVencidos();
            for (UUID id : fila.devidos(50)) {
                fila.entregar(id);
            }
            return null;
        });
    }

    @Scheduled(cron = "${performa.notificacoes.diario-cron:0 0 8 * * *}", zone = "America/Sao_Paulo")
    void diario() {
        SISTEMA.executar(() -> {
            alertas.verificacoesDiarias();
            int apagados = fila.limpar();
            if (apagados > 0) {
                LOG.info("{} envio(s) com mais de 90 dias apagados do histórico", apagados);
            }
            return null;
        });
    }
}
