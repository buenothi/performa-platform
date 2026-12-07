package br.com.performacloud.platform.core.contatos.internal.adaptadores.web;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.contatos.internal.adaptadores.web.ContatoApi.ContatoRequest;
import br.com.performacloud.platform.core.contatos.internal.adaptadores.web.ContatoApi.ContatoResponse;
import br.com.performacloud.platform.core.contatos.internal.aplicacao.ContatoService;
import br.com.performacloud.platform.core.contatos.internal.dominio.Contato;
import jakarta.validation.Valid;

/** Contatos de qualquer empresa, visão do time Performa (Service Manager). */
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/contatos")
class ContatoController {

    private final ContatoService service;

    ContatoController(ContatoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('contatos:ler')")
    List<ContatoResponse> listar(@PathVariable UUID empresaId) {
        return service.listar(empresaId).stream().map(ContatoResponse::de).toList();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('contatos:editar')")
    ResponseEntity<ContatoResponse> criar(@PathVariable UUID empresaId, @Valid @RequestBody ContatoRequest request) {
        Contato c = service.criar(empresaId, request.paraDominio());
        return ResponseEntity.created(URI.create("/api/v1/empresas/" + empresaId + "/contatos/" + c.id()))
                .eTag(ContatoApi.etag(c)).body(ContatoResponse.de(c));
    }

    @GetMapping("/{contatoId}")
    @PreAuthorize("hasAuthority('contatos:ler')")
    ResponseEntity<ContatoResponse> buscar(@PathVariable UUID empresaId, @PathVariable UUID contatoId) {
        Contato c = service.buscar(empresaId, contatoId);
        return ResponseEntity.ok().eTag(ContatoApi.etag(c)).body(ContatoResponse.de(c));
    }

    @PutMapping("/{contatoId}")
    @PreAuthorize("hasAuthority('contatos:editar')")
    ResponseEntity<ContatoResponse> atualizar(@PathVariable UUID empresaId, @PathVariable UUID contatoId,
                                              @RequestHeader("If-Match") String ifMatch,
                                              @Valid @RequestBody ContatoRequest request) {
        Contato c = service.atualizar(empresaId, contatoId, ContatoApi.versao(ifMatch), request.paraDominio());
        return ResponseEntity.ok().eTag(ContatoApi.etag(c)).body(ContatoResponse.de(c));
    }

    /** Anonimiza (LGPD): os dados pessoais somem, o registro fica para o histórico. */
    @DeleteMapping("/{contatoId}")
    @PreAuthorize("hasAuthority('contatos:editar')")
    ResponseEntity<Void> remover(@PathVariable UUID empresaId, @PathVariable UUID contatoId) {
        service.remover(empresaId, contatoId);
        return ResponseEntity.noContent().build();
    }
}
