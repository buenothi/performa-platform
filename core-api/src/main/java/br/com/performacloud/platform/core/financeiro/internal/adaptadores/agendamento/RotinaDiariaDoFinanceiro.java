package br.com.performacloud.platform.core.financeiro.internal.adaptadores.agendamento;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import br.com.performacloud.platform.core.financeiro.internal.aplicacao.RotinaDeCobranca;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * Todo dia de manhã: fatura os contratos ativos, envia as cobranças ao banco, traz os pagamentos e marca os
 * inadimplentes. O webhook do Asaas antecipa os pagamentos ao longo do dia; esta rodada garante que nada escape.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class RotinaDiariaDoFinanceiro {

    private static final Logger LOG = LoggerFactory.getLogger(RotinaDiariaDoFinanceiro.class);
    private static final TenantContext SISTEMA = new TenantContext(new UUID(0, 0), TipoTenant.OPERADOR, "sistema");

    private final RotinaDeCobranca rotina;

    RotinaDiariaDoFinanceiro(RotinaDeCobranca rotina) {
        this.rotina = rotina;
    }

    @Scheduled(cron = "${performa.financeiro.rotina-cron:0 0 6 * * *}", zone = "America/Sao_Paulo")
    void executar() {
        try {
            RotinaDeCobranca.Resumo r = SISTEMA.executar(rotina::executar);
            LOG.info("Rotina do financeiro: {}", r);
        } catch (RuntimeException e) {
            LOG.error("Rotina do financeiro falhou", e);
        }
    }
}
