package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.financeiro.internal.adaptadores.cobranca.AvisosDoAsaas;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.RotinaDeCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * Webhook de cobranças e notas fiscais do Asaas: chega pela rota pública do BFF do Smart Cloud
 * ({@code https://smartcloud.performacloud.com.br/api/v1/publico/financeiro/asaas}) e se autentica pelo token
 * {@code asaas-access-token}, que é o "Token do webhook" de Configurações &gt; Integrações &gt; Asaas. Responde 200 a
 * eventos que não interessam, para o Asaas não pausar a fila.
 */
@RestController
class AsaasWebhookController {

    private static final Logger LOG = LoggerFactory.getLogger(AsaasWebhookController.class);
    private static final TenantContext WEBHOOK = new TenantContext(new UUID(0, 0), TipoTenant.OPERADOR, "asaas");

    private final RotinaDeCobranca rotina;

    AsaasWebhookController(RotinaDeCobranca rotina) {
        this.rotina = rotina;
    }

    @PostMapping("/api/v1/publico/financeiro/asaas")
    ResponseEntity<Void> receber(@RequestHeader(name = "asaas-access-token", required = false) String token,
                                 @RequestBody Map<String, Object> corpo) {
        AvisosDoAsaas.Aviso aviso = AvisosDoAsaas.ler(corpo);
        boolean autentico = WEBHOOK.executar(() -> aviso.idNota() != null
                ? rotina.avisoDeNota(Gateway.ASAAS, token, aviso.idNota(), aviso.situacaoDaNota())
                : rotina.aviso(Gateway.ASAAS, token, aviso.idExterno(), aviso.situacao()));
        if (!autentico) {
            LOG.warn("Webhook do Asaas recusado: token ausente ou diferente do configurado");
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok().build();
    }
}
