package br.com.performacloud.platform.core.vendas.internal.adaptadores.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.ConcluirRequest;
import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.TarefaRequest;
import br.com.performacloud.platform.core.vendas.internal.adaptadores.web.Json.TarefaResponse;
import br.com.performacloud.platform.core.vendas.internal.aplicacao.VendasService;

/** Tarefas de prospecção e follow-up de todos os leads (Vendas &gt; Tarefas). */
@RestController
@RequestMapping("/api/v1/vendas/tarefas")
class TarefaController {

    private final VendasService service;

    TarefaController(VendasService service) {
        this.service = service;
    }

    /** Tarefas em aberto, da mais atrasada à mais distante. {@code responsavel=eu} filtra as do usuário logado. */
    @GetMapping
    @PreAuthorize("hasAuthority('vendas:ler')")
    List<TarefaResponse> abertas(@RequestParam(required = false) String responsavel, @AuthenticationPrincipal Jwt jwt) {
        String resp = "eu".equals(responsavel) ? jwt.getSubject() : responsavel;
        return service.tarefasAbertas(resp).stream().map(TarefaResponse::de).toList();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('vendas:editar')")
    TarefaResponse atualizar(@PathVariable UUID id, @RequestBody TarefaRequest request) {
        return TarefaResponse.de(service.atualizarTarefa(id, request.dados()));
    }

    /** Conclui a tarefa e a leva para a linha do tempo do lead, com a nota de como foi. */
    @PostMapping("/{id}/acoes/concluir")
    @PreAuthorize("hasAuthority('vendas:editar')")
    TarefaResponse concluir(@PathVariable UUID id, @RequestBody(required = false) ConcluirRequest request,
                            @AuthenticationPrincipal Jwt jwt) {
        return TarefaResponse.de(service.concluirTarefa(id, request == null ? null : request.nota(), Json.autor(jwt)));
    }

    @PostMapping("/{id}/acoes/reabrir")
    @PreAuthorize("hasAuthority('vendas:editar')")
    TarefaResponse reabrir(@PathVariable UUID id) {
        return TarefaResponse.de(service.reabrirTarefa(id));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('vendas:editar')")
    ResponseEntity<Void> excluir(@PathVariable UUID id) {
        service.excluirTarefa(id);
        return ResponseEntity.noContent().build();
    }
}
