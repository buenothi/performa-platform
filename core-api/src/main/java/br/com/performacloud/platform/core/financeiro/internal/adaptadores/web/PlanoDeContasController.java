package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.ContaRequest;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.ContaResponse;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.PapelRequest;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.PlanoDeContasService;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.RelatorioService;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Conta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PapelDaConta;
import br.com.performacloud.platform.core.financeiro.internal.dominio.PlanoDeContas;
import br.com.performacloud.platform.core.financeiro.internal.dominio.TipoDeConta;

/** Plano de contas (Financeiro &gt; Plano de contas). */
@RestController
@RequestMapping("/api/v1/financeiro/contas")
class PlanoDeContasController {

    private final PlanoDeContasService service;
    private final RelatorioService relatorios;
    private final Clock clock;

    PlanoDeContasController(PlanoDeContasService service, RelatorioService relatorios, Clock clock) {
        this.service = service;
        this.relatorios = relatorios;
        this.clock = clock;
    }

    /** O plano na ordem do código; com {@code saldos=true}, o saldo de cada conta até {@code ate} (padrão: hoje). */
    @GetMapping
    @PreAuthorize("hasAuthority('financeiro:ler')")
    List<ContaResponse> listar(@RequestParam(defaultValue = "false") boolean saldos,
                               @RequestParam(required = false) LocalDate ate) {
        PlanoDeContas plano = service.plano();
        Map<UUID, BigDecimal> s = saldos ? relatorios.saldos(ate == null ? CalendarioDeFaturamento.hoje(clock) : ate) : null;
        return plano.contas().stream().map(c -> ContaResponse.de(c, plano, s)).toList();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('financeiro:configurar')")
    ResponseEntity<ContaResponse> criar(@RequestBody ContaRequest r, @AuthenticationPrincipal Jwt jwt) {
        if (r.contaPaiId() == null) {
            throw new IllegalArgumentException("Escolha a conta-mãe (os grupos de primeiro nível são fixos)");
        }
        Conta c = service.criar(r.contaPaiId(), r.codigo(), Json.enumeracao(TipoDeConta.class, r.tipo(), "Tipo"),
                r.dados(), Json.autor(jwt));
        return ResponseEntity.created(URI.create("/api/v1/financeiro/contas/" + c.id())).eTag(Json.etag(c.versao()))
                .body(ContaResponse.de(c, service.plano(), null));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('financeiro:configurar')")
    ResponseEntity<ContaResponse> atualizar(@PathVariable UUID id, @RequestHeader("If-Match") String ifMatch,
                                            @RequestBody ContaRequest r, @AuthenticationPrincipal Jwt jwt) {
        Conta c = service.atualizar(id, Json.versao(ifMatch), r.dados(), r.ativa() == null || r.ativa(),
                Json.autor(jwt));
        return ResponseEntity.ok().eTag(Json.etag(c.versao())).body(ContaResponse.de(c, service.plano(), null));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('financeiro:configurar')")
    ResponseEntity<Void> excluir(@PathVariable UUID id) {
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }

    /** Qual conta faz cada papel da automação (ex.: em que banco caem os recebimentos do Asaas). */
    @PutMapping("/papeis/{papel}")
    @PreAuthorize("hasAuthority('financeiro:configurar')")
    ContaResponse definirPapel(@PathVariable String papel, @RequestBody PapelRequest r,
                               @AuthenticationPrincipal Jwt jwt) {
        PapelDaConta p = Json.enumeracao(PapelDaConta.class, papel, "Papel");
        if (p == null || r.contaId() == null) {
            throw new IllegalArgumentException("Informe o papel e a conta");
        }
        Conta c = service.definirPapel(p, r.contaId(), Json.autor(jwt));
        return ContaResponse.de(c, service.plano(), null);
    }
}
