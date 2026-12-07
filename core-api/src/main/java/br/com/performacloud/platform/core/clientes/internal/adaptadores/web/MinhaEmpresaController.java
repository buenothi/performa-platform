package br.com.performacloud.platform.core.clientes.internal.adaptadores.web;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.clientes.internal.adaptadores.web.EmpresaController.DadosCadastraisRequest;
import br.com.performacloud.platform.core.clientes.internal.adaptadores.web.EmpresaController.EmpresaResponse;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.EmpresaService;
import br.com.performacloud.platform.core.clientes.internal.dominio.Empresa;
import br.com.performacloud.platform.core.shared.TenantContext;
import jakarta.validation.Valid;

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
    ResponseEntity<EmpresaResponse> minhaEmpresa() {
        Empresa empresa = service.buscar(TenantContext.exigir().tenantId());
        return ResponseEntity.ok().eTag(EmpresaController.etag(empresa)).body(EmpresaResponse.paraCliente(empresa));
    }

    /** O cliente completa o próprio cadastro. A origem é ignorada (só o time Performa a define). */
    @PutMapping
    @PreAuthorize("hasAuthority('minha-empresa:editar')")
    ResponseEntity<EmpresaResponse> atualizar(@RequestHeader("If-Match") String ifMatch,
                                              @Valid @RequestBody DadosCadastraisRequest request) {
        Empresa empresa = service.atualizar(TenantContext.exigir().tenantId(), EmpresaController.versao(ifMatch),
                request.paraDominio());
        return ResponseEntity.ok().eTag(EmpresaController.etag(empresa)).body(EmpresaResponse.paraCliente(empresa));
    }
}
