package br.com.performacloud.platform.core.contratos.internal.adaptadores.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.AceiteRequest;
import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.ContratoResponse;
import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.ContratoResumo;
import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.MotivoRequest;
import br.com.performacloud.platform.core.contratos.internal.aplicacao.ContratoService;
import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato;
import br.com.performacloud.platform.core.shared.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * Contratos da própria empresa, visão do cliente (Smart Cloud): ler, baixar o PDF, aceitar ou recusar. A empresa
 * vem do token, nunca da URL. Rascunhos não aparecem.
 */
@RestController
@RequestMapping("/api/v1/minha-empresa/contratos")
class MeusContratosController {

    private final ContratoService service;

    MeusContratosController(ContratoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('minha-empresa:ler')")
    List<ContratoResumo> listar() {
        return service.listarDoCliente(empresa()).stream().map(c -> ContratoResumo.de(c, null)).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('minha-empresa:ler')")
    ResponseEntity<ContratoResponse> buscar(@PathVariable UUID id) {
        return ok(service.buscarDoCliente(empresa(), id));
    }

    @GetMapping("/{id}/documento.pdf")
    @PreAuthorize("hasAuthority('minha-empresa:ler')")
    ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        return ContratoController.pdfDe(service, service.buscarDoCliente(empresa(), id));
    }

    /** Aceite simples: vale para o documento cujo hash o cliente confirma. */
    @PostMapping("/{id}/acoes/aceitar")
    @PreAuthorize("hasAuthority('contratos:aceitar')")
    ResponseEntity<ContratoResponse> aceitar(@PathVariable UUID id, @Valid @RequestBody AceiteRequest r,
                                             HttpServletRequest request,
                                             @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        if (!r.concordo()) {
            throw new IllegalArgumentException("Para aceitar, confirme que leu e concorda com o contrato");
        }
        return ok(service.aceitar(empresa(), id, r.hashSha256(), ContratoApi.ip(request), userAgent));
    }

    @PostMapping("/{id}/acoes/recusar")
    @PreAuthorize("hasAuthority('contratos:aceitar')")
    ResponseEntity<ContratoResponse> recusar(@PathVariable UUID id, @Valid @RequestBody MotivoRequest r) {
        return ok(service.recusar(empresa(), id, r.motivo()));
    }

    private static ResponseEntity<ContratoResponse> ok(Contrato c) {
        return ResponseEntity.ok().eTag(ContratoApi.etag(c.versao())).body(ContratoResponse.de(c, null));
    }

    private static UUID empresa() {
        return TenantContext.exigir().tenantId();
    }
}
