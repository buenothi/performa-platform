package br.com.performacloud.platform.core.contratos.internal.adaptadores.agendamento;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import br.com.performacloud.platform.core.contratos.internal.aplicacao.ContratoService;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * Todo dia de madrugada, contratos assinados cuja vigência começou entram em vigor. Roda como "sistema" no tenant
 * da Performa, que enxerga todas as empresas.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class AtivacaoDeContratos {

    private static final Logger LOG = LoggerFactory.getLogger(AtivacaoDeContratos.class);
    private static final TenantContext SISTEMA = new TenantContext(new UUID(0, 0), TipoTenant.OPERADOR, "sistema");

    private final ContratoService service;

    AtivacaoDeContratos(ContratoService service) {
        this.service = service;
    }

    @Scheduled(cron = "${performa.contratos.ativacao-cron:0 10 0 * * *}", zone = "America/Sao_Paulo")
    void ativar() {
        int ativados = SISTEMA.executar(service::ativarOsQueComecaramHoje);
        if (ativados > 0) {
            LOG.info("{} contrato(s) entraram em vigor", ativados);
        }
    }
}
