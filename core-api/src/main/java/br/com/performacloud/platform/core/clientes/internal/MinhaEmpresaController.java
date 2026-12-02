package br.com.performacloud.platform.core.clientes.internal;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.shared.TenantContext;

/** A empresa do usuário logado, visão do cliente (Smart Cloud). */
@RestController
@RequestMapping("/api/v1/minha-empresa")
class MinhaEmpresaController {

    private final EmpresaService service;

    MinhaEmpresaController(EmpresaService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('minha-empresa:ler')")
    ResponseEntity<EmpresaController.EmpresaResponse> minhaEmpresa() {
        Empresa empresa = service.buscar(TenantContext.exigir().tenantId());
        return ResponseEntity.ok().eTag(EmpresaController.etag(empresa)).body(EmpresaController.EmpresaResponse.de(empresa));
    }
}
