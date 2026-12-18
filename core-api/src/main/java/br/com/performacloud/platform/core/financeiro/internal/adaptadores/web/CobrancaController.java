package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.CobrancaRequest;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.CobrancaResponse;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.MotivoRequest;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.ReceberRequest;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.CobrancaService;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.CobrancaService.SituacaoDoCliente;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.RotinaDeCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.CalendarioDeFaturamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.FormaDePagamento;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;

/** Receitas: cobranças dos clientes, faturamento dos contratos e adimplência. */
@RestController
@RequestMapping("/api/v1/financeiro")
class CobrancaController {

    private final CobrancaService service;
    private final RotinaDeCobranca rotina;
    private final Clock clock;

    CobrancaController(CobrancaService service, RotinaDeCobranca rotina, Clock clock) {
        this.service = service;
        this.rotina = rotina;
        this.clock = clock;
    }

    @GetMapping("/cobrancas")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    List<CobrancaResponse> listar(@RequestParam(required = false) String status,
                                  @RequestParam(required = false) UUID empresaId,
                                  @RequestParam(required = false) LocalDate de,
                                  @RequestParam(required = false) LocalDate ate) {
        List<Cobranca> lista = service.listar(Json.enumeracao(StatusDaCobranca.class, status, "Status"), empresaId, de,
                ate);
        Map<UUID, String> nomes = service.nomes(lista);
        LocalDate hoje = CalendarioDeFaturamento.hoje(clock);
        return lista.stream().map(c -> CobrancaResponse.de(c, nomes.get(c.empresaId()), hoje)).toList();
    }

    @GetMapping("/cobrancas/{id}")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    CobrancaResponse buscar(@PathVariable UUID id) {
        return resposta(service.buscar(id));
    }

    /** Cobrança avulsa (fora dos contratos). */
    @PostMapping("/cobrancas")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    ResponseEntity<CobrancaResponse> criar(@RequestBody CobrancaRequest r, @AuthenticationPrincipal Jwt jwt) {
        if (r.empresaId() == null) {
            throw new IllegalArgumentException("Empresa obrigatória");
        }
        boolean banco = Boolean.TRUE.equals(r.enviarAoBanco());
        Cobranca c = service.criarAvulsa(r.empresaId(), r.descricao(), r.valor(), r.vencimento(), r.competencia(),
                Json.enumeracao(FormaDePagamento.class, r.forma(), "Forma de pagamento"), r.contaReceitaId(), false,
                Json.autor(jwt));
        if (banco) {
            c = rotina.enviar(c.id());
        }
        return ResponseEntity.created(URI.create("/api/v1/financeiro/cobrancas/" + c.id())).body(resposta(c));
    }

    @PostMapping("/cobrancas/{id}/acoes/receber")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    CobrancaResponse receber(@PathVariable UUID id, @RequestBody ReceberRequest r, @AuthenticationPrincipal Jwt jwt) {
        return resposta(service.receber(id, r.data(), r.valorRecebido(), r.tarifa(), r.contaId(), Json.autor(jwt)));
    }

    @PostMapping("/cobrancas/{id}/acoes/cancelar")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    CobrancaResponse cancelar(@PathVariable UUID id, @RequestBody MotivoRequest r, @AuthenticationPrincipal Jwt jwt) {
        return resposta(rotina.cancelar(id, r.motivo(), Json.autor(jwt)));
    }

    /** Manda ao banco de cobrança (ou tenta de novo depois de um erro). */
    @PostMapping("/cobrancas/{id}/acoes/enviar")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    CobrancaResponse enviar(@PathVariable UUID id) {
        return resposta(rotina.enviar(id));
    }

    /** Roda agora a rotina diária: fatura os contratos, envia, busca pagamentos e marca os vencidos. */
    @PostMapping("/faturamento/acoes/executar")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    RotinaDeCobranca.Resumo executar() {
        return rotina.executar();
    }

    /** Adimplentes e inadimplentes. */
    @GetMapping("/adimplencia")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    List<SituacaoDoCliente> adimplencia() {
        return service.adimplencia(CalendarioDeFaturamento.hoje(clock));
    }

    private CobrancaResponse resposta(Cobranca c) {
        return CobrancaResponse.de(c, service.nomes(List.of(c)).get(c.empresaId()), CalendarioDeFaturamento.hoje(clock));
    }
}
