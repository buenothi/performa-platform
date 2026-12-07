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
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.contatos.internal.aplicacao.ContatoService;
import br.com.performacloud.platform.core.contatos.internal.dominio.Contato;
import jakarta.validation.Valid;

/** Contatos da própria empresa, visão do cliente (Smart Cloud). A empresa vem do token, nunca da URL. */
@RestController
@RequestMapping("/api/v1/minha-empresa/contatos")
class MeusContatosController {

    private final ContatoService service;

    MeusContatosController(ContatoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('minha-empresa:ler')")
    List<ContatoResponse> listar() {
        return service.listar(empresa()).stream().map(ContatoResponse::de).toList();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('minha-empresa:editar')")
    ResponseEntity<ContatoResponse> criar(@Valid @RequestBody ContatoRequest request) {
        Contato c = service.criar(empresa(), request.paraDominio());
        return ResponseEntity.created(URI.create("/api/v1/minha-empresa/contatos/" + c.id()))
                .eTag(ContatoApi.etag(c)).body(ContatoResponse.de(c));
    }

    @PutMapping("/{contatoId}")
    @PreAuthorize("hasAuthority('minha-empresa:editar')")
    ResponseEntity<ContatoResponse> atualizar(@PathVariable UUID contatoId,
                                              @RequestHeader("If-Match") String ifMatch,
                                              @Valid @RequestBody ContatoRequest request) {
        Contato c = service.atualizar(empresa(), contatoId, ContatoApi.versao(ifMatch), request.paraDominio());
        return ResponseEntity.ok().eTag(ContatoApi.etag(c)).body(ContatoResponse.de(c));
    }

    @DeleteMapping("/{contatoId}")
    @PreAuthorize("hasAuthority('minha-empresa:editar')")
    ResponseEntity<Void> remover(@PathVariable UUID contatoId) {
        service.remover(empresa(), contatoId);
        return ResponseEntity.noContent().build();
    }

    private static UUID empresa() {
        return TenantContext.exigir().tenantId();
    }
}
