package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.ConfiguracaoNfseJson;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.MotivoRequest;
import br.com.performacloud.platform.core.financeiro.internal.adaptadores.web.Json.NotaFiscalResponse;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.NotaFiscalService;
import br.com.performacloud.platform.core.financeiro.internal.aplicacao.RotinaDeCobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfse;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaNota;

/** Notas fiscais de serviço (NFS-e) e as regras de emissão. */
@RestController
@RequestMapping("/api/v1/financeiro")
class NotaFiscalController {

    private final NotaFiscalService service;
    private final RotinaDeCobranca rotina;
    private final Empresas empresas;

    NotaFiscalController(NotaFiscalService service, RotinaDeCobranca rotina, Empresas empresas) {
        this.service = service;
        this.rotina = rotina;
        this.empresas = empresas;
    }

    @GetMapping("/notas-fiscais")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    List<NotaFiscalResponse> listar(@RequestParam(required = false) String status,
                                    @RequestParam(required = false) UUID empresaId,
                                    @RequestParam(required = false) LocalDate de,
                                    @RequestParam(required = false) LocalDate ate) {
        List<NotaFiscal> lista = service.listar(Json.enumeracao(StatusDaNota.class, status, "Status"), empresaId, de,
                ate);
        Map<UUID, String> nomes = empresas.razoesSociais(lista.stream().map(NotaFiscal::empresaId).distinct().toList());
        return lista.stream().map(n -> NotaFiscalResponse.de(n, nomes.get(n.empresaId()))).toList();
    }

    @GetMapping("/notas-fiscais/{id}")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    NotaFiscalResponse buscar(@PathVariable UUID id) {
        return resposta(service.buscar(id));
    }

    /** Pede o cancelamento ao emissor; a prefeitura confirma depois. */
    @PostMapping("/notas-fiscais/{id}/acoes/cancelar")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    NotaFiscalResponse cancelar(@PathVariable UUID id, @RequestBody MotivoRequest r, @AuthenticationPrincipal Jwt jwt) {
        return resposta(rotina.cancelarNota(id, r.motivo(), Json.autor(jwt)));
    }

    /** Busca agora no emissor a situação das notas agendadas e em cancelamento. */
    @PostMapping("/notas-fiscais/acoes/sincronizar")
    @PreAuthorize("hasAuthority('financeiro:editar')")
    ResponseEntity<Void> sincronizar() {
        rotina.sincronizarNotas();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/configuracao/nfse")
    @PreAuthorize("hasAuthority('financeiro:ler')")
    ResponseEntity<ConfiguracaoNfseJson> configuracao() {
        ConfiguracaoNfse c = service.configuracao();
        return ResponseEntity.ok().eTag(Json.etag(c.versao()))
                .body(ConfiguracaoNfseJson.de(c, rotina.emissorConfigurado()));
    }

    @PutMapping("/configuracao/nfse")
    @PreAuthorize("hasAuthority('financeiro:configurar')")
    ResponseEntity<ConfiguracaoNfseJson> salvarConfiguracao(@RequestHeader("If-Match") String ifMatch,
                                                            @RequestBody ConfiguracaoNfseJson r,
                                                            @AuthenticationPrincipal Jwt jwt) {
        ConfiguracaoNfse c = service.salvarConfiguracao(r.configuracao(Json.versao(ifMatch)), Json.autor(jwt));
        return ResponseEntity.ok().eTag(Json.etag(c.versao()))
                .body(ConfiguracaoNfseJson.de(c, rotina.emissorConfigurado()));
    }

    private NotaFiscalResponse resposta(NotaFiscal n) {
        return NotaFiscalResponse.de(n, empresas.razoesSociais(List.of(n.empresaId())).get(n.empresaId()));
    }
}
