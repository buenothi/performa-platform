package br.com.performacloud.platform.core.vendas.internal.adaptadores.web;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;
import br.com.performacloud.platform.core.vendas.CapturaDeLeads.LeadCapturado;
import br.com.performacloud.platform.core.vendas.CapturaDeLeads.Utm;
import br.com.performacloud.platform.core.vendas.internal.aplicacao.VendasService;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Formulário público de captura (Smart Cloud /conhecer, link da bio e dos anúncios). Sem login: o BFF do Smart Cloud
 * repassa sem token e manda o IP de quem enviou em {@value #IP_DO_CLIENTE}. Proteções: limite por IP e geral
 * ({@link LimiteDeEnvios}) e um campo isca ({@code website}) que fica escondido para pessoas e que robôs preenchem.
 * O lead é gravado como o usuário técnico {@value #USUARIO}, no contexto do time Performa.
 */
@RestController
@RequestMapping("/api/v1/publico/leads")
class CapturaPublicaController {

    static final String IP_DO_CLIENTE = "X-Performa-Ip-Cliente";
    static final String USUARIO = "captura-publica";
    private static final TenantContext CAPTURA = new TenantContext(new UUID(0, 0), TipoTenant.OPERADOR, USUARIO);
    private static final Logger LOG = LoggerFactory.getLogger(CapturaPublicaController.class);
    private static final Recebido RECEBIDO = new Recebido("Recebemos seus dados. Vamos falar com você pelo WhatsApp.");

    private final VendasService service;
    private final LimiteDeEnvios limite;

    CapturaPublicaController(VendasService service, LimiteDeEnvios limite) {
        this.service = service;
        this.limite = limite;
    }

    record Formulario(String nome, String whatsapp, String email, String empresa, String utmSource, String utmMedium,
                      String utmCampaign, String utmContent, String website) {
    }

    record Recebido(String mensagem) {
    }

    @PostMapping
    ResponseEntity<?> receber(@RequestBody Formulario f, HttpServletRequest request) {
        String ip = ipDe(request);
        Optional<Duration> espera = limite.tentar(ip);
        if (espera.isPresent()) {
            long segundos = Math.max(1, espera.get().toSeconds());
            ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                    "Muitos envios seguidos. Tente de novo em alguns minutos.");
            p.setTitle("Muitos envios");
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, Long.toString(segundos)).body(p);
        }
        if (f.website() != null && !f.website().isBlank()) {
            // Robô: responde igual a um envio certo, para ele não aprender a contornar, e não grava nada.
            LOG.info("Formulário público descartado pelo campo isca (ip {})", ip);
            return ResponseEntity.accepted().body(RECEBIDO);
        }
        if (f.whatsapp() == null || f.whatsapp().isBlank()) {
            throw new IllegalArgumentException("Informe o WhatsApp com DDD");
        }
        LeadCapturado lead = new LeadCapturado(null, null, null, f.nome(), f.empresa(), f.email(), null, f.whatsapp(),
                null, new Utm(f.utmSource(), f.utmMedium(), f.utmCampaign(), f.utmContent()));
        CAPTURA.executar(() -> service.registrar(lead));
        return ResponseEntity.accepted().body(RECEBIDO);
    }

    /** IP que o BFF viu (já resolvido o proxy da frente); sem o BFF, o endereço da conexão. */
    private static String ipDe(HttpServletRequest request) {
        String doBff = request.getHeader(IP_DO_CLIENTE);
        return doBff == null || doBff.isBlank() ? request.getRemoteAddr() : doBff.strip();
    }
}
