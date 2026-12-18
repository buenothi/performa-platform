package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.EstornoRequest;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.LancamentoRequest;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.LancamentoResponse;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.EscrituracaoService;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.PlanoDeContasService;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Lancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.OrigemDoLancamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PlanoDeContas;

/** Livro de lançamentos (diário): consulta, lançamento manual e estorno. */
@RestController
@RequestMapping("/api/v1/financeiro/lancamentos")
class LancamentoController {

    private final EscrituracaoService service;
    private final PlanoDeContasService plano;

    LancamentoController(EscrituracaoService service, PlanoDeContasService plano) {
        this.service = service;
        this.plano = plano;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('financeiro:ler')")
    List<LancamentoResponse> listar(@RequestParam(required = false) LocalDate de,
                                    @RequestParam(required = false) LocalDate ate,
                                    @RequestParam(required = false) UUID contaId,
                                    @RequestParam(required = false) String origem,
                                    @RequestParam(required = false) String busca) {
        PlanoDeContas p = plano.plano();
        return service.listar(de, ate, contaId, Json.enumeracao(OrigemDoLancamento.class, origem, "Origem"), busca)
                .stream().map(l -> LancamentoResponse.de(l, p)).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    LancamentoResponse buscar(@PathVariable UUID id) {
        return LancamentoResponse.de(service.buscar(id), plano.plano());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('financeiro:editar')")
    ResponseEntity<LancamentoResponse> lancar(@RequestBody LancamentoRequest r, @AuthenticationPrincipal Jwt jwt) {
        Lancamento l = service.lancarManual(r.data(), r.historico(), r.documento(), r.lista(), Json.autor(jwt));
        return ResponseEntity.created(URI.create("/api/v1/financeiro/lancamentos/" + l.id()))
                .body(LancamentoResponse.de(l, plano.plano()));
    }

    @PostMapping("/{id}/acoes/estornar")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    ResponseEntity<LancamentoResponse> estornar(@PathVariable UUID id, @RequestBody EstornoRequest r,
                                                @AuthenticationPrincipal Jwt jwt) {
        if (r.motivo() == null || r.motivo().isBlank()) {
            throw new IllegalArgumentException("Motivo do estorno obrigatório");
        }
        Lancamento l = service.estornarManual(id, r.data(), r.motivo(), Json.autor(jwt));
        return ResponseEntity.status(201).body(LancamentoResponse.de(l, plano.plano()));
    }
}
