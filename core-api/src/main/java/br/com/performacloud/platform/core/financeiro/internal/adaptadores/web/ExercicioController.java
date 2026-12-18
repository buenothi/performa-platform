package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.BloqueioRequest;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.FechamentoResponse;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.MotivoRequest;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.ExercicioService;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.ExercicioService.SituacaoDoExercicio;

/** Fechamento: encerramento do exercício e bloqueio do período. */
@RestController
@RequestMapping("/api/v1/financeiro/fechamento")
class ExercicioController {

    private final ExercicioService service;

    ExercicioController(ExercicioService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('financeiro:ler')")
    FechamentoResponse situacao() {
        return FechamentoResponse.de(service.situacao());
    }

    /** Fecha o período até a data (nula reabre o que não está num exercício encerrado). */
    @PutMapping("/bloqueio")
    @PreAuthorize("hasAuthority('financeiro:configurar')")
    FechamentoResponse bloquear(@RequestBody BloqueioRequest r) {
        service.bloquearAte(r.ate());
        return FechamentoResponse.de(service.situacao());
    }

    @PostMapping("/exercicios/{ano}/acoes/encerrar")
    @PreAuthorize("hasAuthority('financeiro:configurar')")
    SituacaoDoExercicio encerrar(@PathVariable int ano, @AuthenticationPrincipal Jwt jwt) {
        return service.encerrar(ano, Json.autor(jwt));
    }

    @PostMapping("/exercicios/{ano}/acoes/reabrir")
    @PreAuthorize("hasAuthority('financeiro:configurar')")
    SituacaoDoExercicio reabrir(@PathVariable int ano, @RequestBody MotivoRequest r,
                                @AuthenticationPrincipal Jwt jwt) {
        return service.reabrir(ano, r.motivo(), Json.autor(jwt));
    }
}
