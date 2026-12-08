package br.com.performacloud.platform.core.contratos.internal.adaptadores.web;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.ContratoRequest;
import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.ContratoResponse;
import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.ContratoResumo;
import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.ModeloDoContrato;
import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.MotivoRequest;
import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.PreviaResponse;
import br.com.performacloud.platform.core.contratos.internal.aplicacao.ContratoService;
import br.com.performacloud.platform.core.contratos.internal.aplicacao.ModeloService;
import br.com.performacloud.platform.core.contratos.internal.aplicacao.Previa;
import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.StatusContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.VersaoDoModelo;
import jakarta.validation.Valid;

/** Contratos, visão do time Performa (Service Manager). Transições são ações explícitas, nunca PATCH de status. */
@RestController
@RequestMapping("/api/v1")
class ContratoController {

    private final ContratoService service;
    private final ModeloService modelos;

    ContratoController(ContratoService service, ModeloService modelos) {
        this.service = service;
        this.modelos = modelos;
    }

    /** Todos os contratos, para a tela de Contratos. */
    @GetMapping("/contratos")
    @PreAuthorize("hasAuthority('contratos:ler')")
    List<ContratoResumo> listarTodos(@RequestParam(required = false) StatusContrato status) {
        return resumos(service.listar(null, status));
    }

    @GetMapping("/empresas/{empresaId}/contratos")
    @PreAuthorize("hasAuthority('contratos:ler')")
    List<ContratoResumo> listar(@PathVariable UUID empresaId) {
        return resumos(service.listar(empresaId, null));
    }

    @PostMapping("/empresas/{empresaId}/contratos")
    @PreAuthorize("hasAuthority('contratos:editar')")
    ResponseEntity<ContratoResponse> criar(@PathVariable UUID empresaId, @Valid @RequestBody ContratoRequest r) {
        Contrato c = service.criar(empresaId, r.modeloId(), r.paraDominio());
        return ResponseEntity.created(URI.create(base(empresaId) + "/" + c.id()))
                .eTag(ContratoApi.etag(c.versao())).body(resposta(c));
    }

    @GetMapping("/empresas/{empresaId}/contratos/{id}")
    @PreAuthorize("hasAuthority('contratos:ler')")
    ResponseEntity<ContratoResponse> buscar(@PathVariable UUID empresaId, @PathVariable UUID id) {
        return ok(service.buscar(empresaId, id));
    }

    @PutMapping("/empresas/{empresaId}/contratos/{id}")
    @PreAuthorize("hasAuthority('contratos:editar')")
    ResponseEntity<ContratoResponse> editar(@PathVariable UUID empresaId, @PathVariable UUID id,
                                            @RequestHeader("If-Match") String ifMatch,
                                            @Valid @RequestBody ContratoRequest r) {
        return ok(service.editar(empresaId, id, ContratoApi.versao(ifMatch), r.modeloId(), r.paraDominio()));
    }

    /** O documento como sairia agora e o que falta para enviar. */
    @GetMapping("/empresas/{empresaId}/contratos/{id}/pre-visualizacao")
    @PreAuthorize("hasAuthority('contratos:ler')")
    PreviaResponse preVisualizar(@PathVariable UUID empresaId, @PathVariable UUID id) {
        Previa p = service.preVisualizar(empresaId, id);
        return new PreviaResponse(p.html(), p.pendencias());
    }

    @PostMapping("/empresas/{empresaId}/contratos/{id}/acoes/enviar-assinatura")
    @PreAuthorize("hasAuthority('contratos:editar')")
    ResponseEntity<ContratoResponse> enviar(@PathVariable UUID empresaId, @PathVariable UUID id,
                                            @RequestHeader("If-Match") String ifMatch) {
        return ok(service.enviarParaAssinatura(empresaId, id, ContratoApi.versao(ifMatch)));
    }

    @PostMapping("/empresas/{empresaId}/contratos/{id}/acoes/reabrir")
    @PreAuthorize("hasAuthority('contratos:editar')")
    ResponseEntity<ContratoResponse> reabrir(@PathVariable UUID empresaId, @PathVariable UUID id,
                                             @RequestHeader("If-Match") String ifMatch,
                                             @Valid @RequestBody MotivoRequest r) {
        return ok(service.reabrir(empresaId, id, ContratoApi.versao(ifMatch), r.motivo()));
    }

    @PostMapping("/empresas/{empresaId}/contratos/{id}/acoes/cancelar")
    @PreAuthorize("hasAuthority('contratos:editar')")
    ResponseEntity<ContratoResponse> cancelar(@PathVariable UUID empresaId, @PathVariable UUID id,
                                              @RequestHeader("If-Match") String ifMatch,
                                              @Valid @RequestBody MotivoRequest r) {
        return ok(service.cancelar(empresaId, id, ContratoApi.versao(ifMatch), r.motivo()));
    }

    @PostMapping("/empresas/{empresaId}/contratos/{id}/acoes/ativar")
    @PreAuthorize("hasAuthority('contratos:ativar')")
    ResponseEntity<ContratoResponse> ativar(@PathVariable UUID empresaId, @PathVariable UUID id,
                                            @RequestHeader("If-Match") String ifMatch) {
        return ok(service.ativar(empresaId, id, ContratoApi.versao(ifMatch)));
    }

    @GetMapping("/empresas/{empresaId}/contratos/{id}/documento.pdf")
    @PreAuthorize("hasAuthority('contratos:ler')")
    ResponseEntity<byte[]> pdf(@PathVariable UUID empresaId, @PathVariable UUID id) {
        return pdfDe(service, service.buscar(empresaId, id));
    }

    static ResponseEntity<byte[]> pdfDe(ContratoService service, Contrato c) {
        byte[] conteudo = service.pdf(c);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(c.numero() + ".pdf").build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(conteudo);
    }

    private List<ContratoResumo> resumos(List<Contrato> contratos) {
        Map<UUID, String> nomes = service.razoesSociais(contratos.stream().map(Contrato::empresaId).distinct().toList());
        return contratos.stream().map(c -> ContratoResumo.de(c, nomes.get(c.empresaId()))).toList();
    }

    private ResponseEntity<ContratoResponse> ok(Contrato c) {
        return ResponseEntity.ok().eTag(ContratoApi.etag(c.versao())).body(resposta(c));
    }

    private ContratoResponse resposta(Contrato c) {
        VersaoDoModelo v = modelos.versao(c.modeloVersaoId());
        return ContratoResponse.de(c, ModeloDoContrato.de(v, modelos.buscar(v.modeloId()).nome()));
    }

    private static String base(UUID empresaId) {
        return "/api/v1/empresas/" + empresaId + "/contratos";
    }
}
