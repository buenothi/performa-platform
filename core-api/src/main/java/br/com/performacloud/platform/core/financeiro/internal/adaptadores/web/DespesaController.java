package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

import java.net.URI;
import java.time.Clock;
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

import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.DespesaRequest;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.DespesaResponse;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.MotivoRequest;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.PagarRequest;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.DespesaService;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.PlanoDeContasService;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Despesa;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PlanoDeContas;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaDespesa;

/** Despesas: contas a pagar. */
@RestController
@RequestMapping("/api/v1/financeiro/despesas")
class DespesaController {

    private final DespesaService service;
    private final PlanoDeContasService plano;
    private final Clock clock;

    DespesaController(DespesaService service, PlanoDeContasService plano, Clock clock) {
        this.service = service;
        this.plano = plano;
        this.clock = clock;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('financeiro:ler')")
    List<DespesaResponse> listar(@RequestParam(required = false) String status,
                                 @RequestParam(required = false) LocalDate de,
                                 @RequestParam(required = false) LocalDate ate) {
        PlanoDeContas p = plano.plano();
        LocalDate hoje = CalendarioDeFaturamento.hoje(clock);
        return service.listar(Json.enumeracao(StatusDaDespesa.class, status, "Status"), de, ate).stream()
                .map(d -> DespesaResponse.de(d, p, hoje)).toList();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('financeiro:editar')")
    ResponseEntity<DespesaResponse> registrar(@RequestBody DespesaRequest r, @AuthenticationPrincipal Jwt jwt) {
        Despesa d = service.registrar(r.dados(), r.pagaEm(), r.contaPagamentoId(), Json.autor(jwt));
        return ResponseEntity.created(URI.create("/api/v1/financeiro/despesas/" + d.id())).body(resposta(d));
    }

    @PostMapping("/{id}/acoes/pagar")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    DespesaResponse pagar(@PathVariable UUID id, @RequestBody PagarRequest r, @AuthenticationPrincipal Jwt jwt) {
        return resposta(service.pagar(id, r.data(), r.contaId(), Json.autor(jwt)));
    }

    /** Pagamento lançado por engano: estorna e a despesa volta a ficar a pagar. */
    @PostMapping("/{id}/acoes/desfazer-pagamento")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    DespesaResponse desfazerPagamento(@PathVariable UUID id, @RequestBody MotivoRequest r,
                                      @AuthenticationPrincipal Jwt jwt) {
        return resposta(service.desfazerPagamento(id, r.motivo(), Json.autor(jwt)));
    }

    @PostMapping("/{id}/acoes/cancelar")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    DespesaResponse cancelar(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return resposta(service.cancelar(id, Json.autor(jwt)));
    }

    private DespesaResponse resposta(Despesa d) {
        return DespesaResponse.de(d, plano.plano(), CalendarioDeFaturamento.hoje(clock));
    }
}
