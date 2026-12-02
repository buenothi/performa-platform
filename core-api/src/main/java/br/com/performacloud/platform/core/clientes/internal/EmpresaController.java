package br.com.performacloud.platform.core.clientes.internal;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Empresas, visão do time Performa (Service Manager). */
@RestController
@RequestMapping("/api/v1/empresas")
class EmpresaController {

    private final EmpresaService service;

    EmpresaController(EmpresaService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('clientes:ler')")
    List<EmpresaResponse> listar(@RequestParam(required = false) Estagio estagio,
                                 @RequestParam(required = false) @Min(1) @Max(200) Integer limite) {
        return service.listar(estagio, limite).stream().map(EmpresaResponse::de).toList();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('clientes:criar')")
    ResponseEntity<EmpresaResponse> criar(@Valid @RequestBody EmpresaRequest request) {
        Empresa empresa = service.criar(new EmpresaService.NovaEmpresa(request.documento(), request.razaoSocial(),
                request.nomeFantasia(), request.segmento(), request.qtdUsuarios()));
        return ResponseEntity.created(URI.create("/api/v1/empresas/" + empresa.getId()))
                .eTag(etag(empresa))
                .body(EmpresaResponse.de(empresa));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('clientes:ler')")
    ResponseEntity<EmpresaResponse> buscar(@PathVariable UUID id) {
        Empresa empresa = service.buscar(id);
        return ResponseEntity.ok().eTag(etag(empresa)).body(EmpresaResponse.de(empresa));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('clientes:editar')")
    ResponseEntity<EmpresaResponse> atualizar(@PathVariable UUID id,
                                              @RequestHeader("If-Match") String ifMatch,
                                              @Valid @RequestBody AtualizacaoRequest request) {
        Empresa empresa = service.atualizar(id, versao(ifMatch), new EmpresaService.AtualizacaoEmpresa(
                request.razaoSocial(), request.nomeFantasia(), request.segmento(), request.qtdUsuarios()));
        return ResponseEntity.ok().eTag(etag(empresa)).body(EmpresaResponse.de(empresa));
    }

    static String etag(Empresa empresa) {
        return "\"" + empresa.getVersao() + "\"";
    }

    static long versao(String ifMatch) {
        try {
            return Long.parseLong(ifMatch.replace("W/", "").replace("\"", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("If-Match inválido");
        }
    }

    record EmpresaRequest(
            @NotBlank String documento,
            @NotBlank @Size(max = 200) String razaoSocial,
            @Size(max = 200) String nomeFantasia,
            Segmento segmento,
            @Min(0) Integer qtdUsuarios) {
    }

    record AtualizacaoRequest(
            @NotBlank @Size(max = 200) String razaoSocial,
            @Size(max = 200) String nomeFantasia,
            Segmento segmento,
            @Min(0) Integer qtdUsuarios) {
    }

    record EmpresaResponse(UUID id, TipoPessoa tipoPessoa, String documento, String razaoSocial, String nomeFantasia,
                           Segmento segmento, Integer qtdUsuarios, Estagio estagio, Instant criadoEm,
                           Instant atualizadoEm, long versao) {

        static EmpresaResponse de(Empresa e) {
            return new EmpresaResponse(e.getId(), e.getTipoPessoa(), e.getDocumento(), e.getRazaoSocial(),
                    e.getNomeFantasia(), e.getSegmento(), e.getQtdUsuarios(), e.getEstagio(), e.getCriadoEm(),
                    e.getAtualizadoEm(), e.getVersao());
        }
    }
}
