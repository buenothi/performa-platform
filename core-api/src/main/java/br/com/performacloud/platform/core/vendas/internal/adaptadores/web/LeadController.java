package br.com.performacloud.platform.core.vendas.internal.adaptadores.web;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.ConverterRequest;
import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.InteracaoRequest;
import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.InteracaoResponse;
import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.LeadRequest;
import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.LeadResponse;
import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.MoverRequest;
import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.TarefaRequest;
import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.TarefaResponse;
import br.com.performacloud.platform.core.vendas.internal.aplicacao.VendasService;
import br.com.performacloud.platform.core.vendas.internal.dominio.Canal;
import br.com.performacloud.platform.core.vendas.internal.dominio.EstagioDoLead;
import br.com.performacloud.platform.core.vendas.internal.dominio.Lead;
import br.com.performacloud.platform.core.vendas.internal.dominio.TipoDeInteracao;

/** Leads do funil de vendas (Service Manager &gt; Vendas). Só o time Performa. */
@RestController
@RequestMapping("/api/v1/vendas/leads")
class LeadController {

    private final VendasService service;

    LeadController(VendasService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('vendas:ler')")
    List<LeadResponse> listar(@RequestParam(required = false) String estagio,
                              @RequestParam(required = false) String canal,
                              @RequestParam(required = false) String responsavel,
                              @RequestParam(required = false) String busca,
                              @AuthenticationPrincipal Jwt jwt) {
        String resp = "eu".equals(responsavel) ? jwt.getSubject() : responsavel;
        return service.listar(Json.enumeracao(EstagioDoLead.class, estagio, "Estágio"),
                        Json.enumeracao(Canal.class, canal, "Canal"), resp, busca)
                .stream().map(LeadResponse::de).toList();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('vendas:editar')")
    ResponseEntity<LeadResponse> criar(@RequestBody LeadRequest request, @AuthenticationPrincipal Jwt jwt) {
        Lead lead = service.criar(request.dados(), request.responsavel(), Json.autor(jwt));
        return ResponseEntity.created(URI.create("/api/v1/vendas/leads/" + lead.id()))
                .eTag(Json.etag(lead.versao())).body(LeadResponse.de(lead));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('vendas:ler')")
    ResponseEntity<LeadResponse> buscar(@PathVariable UUID id) {
        Lead lead = service.buscar(id);
        return ResponseEntity.ok().eTag(Json.etag(lead.versao())).body(LeadResponse.de(lead));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('vendas:editar')")
    ResponseEntity<LeadResponse> atualizar(@PathVariable UUID id, @RequestHeader("If-Match") String ifMatch,
                                           @RequestBody LeadRequest request, @AuthenticationPrincipal Jwt jwt) {
        Lead lead = service.atualizar(id, Json.versao(ifMatch), request.dados(), request.responsavel(), Json.autor(jwt));
        return ResponseEntity.ok().eTag(Json.etag(lead.versao())).body(LeadResponse.de(lead));
    }

    /** Muda o estágio (arrastar o cartão no funil). Perdido exige o motivo. */
    @PostMapping("/{id}/acoes/mover")
    @PreAuthorize("hasAuthority('vendas:editar')")
    ResponseEntity<LeadResponse> mover(@PathVariable UUID id, @RequestHeader("If-Match") String ifMatch,
                                       @RequestBody MoverRequest request, @AuthenticationPrincipal Jwt jwt) {
        EstagioDoLead estagio = Json.enumeracao(EstagioDoLead.class, request.estagio(), "Estágio");
        Lead lead = service.mover(id, Json.versao(ifMatch), estagio, request.motivo(), Json.autor(jwt));
        return ResponseEntity.ok().eTag(Json.etag(lead.versao())).body(LeadResponse.de(lead));
    }

    /**
     * Liga o lead à empresa que o time acabou de cadastrar a partir dele (Nova empresa) e o marca como Ganho.
     * Exige também poder cadastrar empresas, porque é o fim desse fluxo.
     */
    @PostMapping("/{id}/acoes/converter")
    @PreAuthorize("hasAuthority('vendas:editar') and hasAuthority('clientes:criar')")
    ResponseEntity<LeadResponse> converter(@PathVariable UUID id, @RequestBody ConverterRequest request,
                                           @AuthenticationPrincipal Jwt jwt) {
        Lead lead = service.converter(id, request.empresaId(), Json.autor(jwt));
        return ResponseEntity.ok().eTag(Json.etag(lead.versao())).body(LeadResponse.de(lead));
    }

    @GetMapping("/{id}/interacoes")
    @PreAuthorize("hasAuthority('vendas:ler')")
    List<InteracaoResponse> interacoes(@PathVariable UUID id) {
        return service.interacoes(id).stream().map(InteracaoResponse::de).toList();
    }

    @PostMapping("/{id}/interacoes")
    @PreAuthorize("hasAuthority('vendas:editar')")
    ResponseEntity<InteracaoResponse> registrar(@PathVariable UUID id, @RequestBody InteracaoRequest request,
                                                @AuthenticationPrincipal Jwt jwt) {
        TipoDeInteracao tipo = Json.enumeracao(TipoDeInteracao.class, request.tipo(), "Tipo de interação");
        return ResponseEntity.status(201)
                .body(InteracaoResponse.de(service.registrarInteracao(id, tipo, request.descricao(), Json.autor(jwt))));
    }

    @GetMapping("/{id}/tarefas")
    @PreAuthorize("hasAuthority('vendas:ler')")
    List<TarefaResponse> tarefas(@PathVariable UUID id) {
        return service.tarefasDoLead(id).stream().map(TarefaResponse::de).toList();
    }

    @PostMapping("/{id}/tarefas")
    @PreAuthorize("hasAuthority('vendas:editar')")
    ResponseEntity<TarefaResponse> criarTarefa(@PathVariable UUID id, @RequestBody TarefaRequest request,
                                               @AuthenticationPrincipal Jwt jwt) {
        var t = service.criarTarefa(id, request.dados(), Json.autor(jwt));
        return ResponseEntity.created(URI.create("/api/v1/vendas/tarefas/" + t.id())).body(TarefaResponse.de(t));
    }
}
