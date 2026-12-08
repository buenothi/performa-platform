package br.com.performacloud.platform.core.contratos.internal.adaptadores.web;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.contratos.internal.adaptadores.web.ContratoApi.PreviaResponse;
import br.com.performacloud.platform.core.contratos.internal.aplicacao.ModeloService;
import br.com.performacloud.platform.core.contratos.internal.aplicacao.Previa;
import br.com.performacloud.platform.core.contratos.internal.dominio.CatalogoDeVariaveis;
import br.com.performacloud.platform.core.contratos.internal.dominio.Modelo;
import br.com.performacloud.platform.core.contratos.internal.dominio.Variavel;
import br.com.performacloud.platform.core.contratos.internal.dominio.VersaoDoModelo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Modelos de contrato: editor do jurídico no Service Manager. */
@RestController
@RequestMapping("/api/v1/modelos")
class ModeloController {

    private final ModeloService service;

    ModeloController(ModeloService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('modelos:ler')")
    List<ModeloResumo> listar() {
        return service.listar().stream().map(ModeloResumo::de).toList();
    }

    /** O que o editor pode inserir: variáveis do cadastro, campos dos itens e funções de formatação. */
    @GetMapping("/variaveis")
    @PreAuthorize("hasAuthority('modelos:ler')")
    CatalogoResponse variaveis() {
        return new CatalogoResponse(
                CatalogoDeVariaveis.variaveis().stream().map(VariavelJson::de).toList(),
                CatalogoDeVariaveis.camposDoItem().stream().map(VariavelJson::de).toList(),
                List.of(new Funcao("moeda", "{{moeda contrato.valor_mensal_total}}", "R$ 1.250,00"),
                        new Funcao("extenso", "{{extenso contrato.valor_mensal_total}}",
                                "mil duzentos e cinquenta reais"),
                        new Funcao("numero_extenso", "{{numero_extenso contrato.vigencia_meses}}", "doze"),
                        new Funcao("documento", "{{documento empresa.documento}}", "11.222.333/0001-81"),
                        new Funcao("cep", "{{cep empresa.endereco.cep}}", "01001-000"),
                        new Funcao("data", "{{data contrato.vigencia_inicio}}", "01/01/2027"),
                        new Funcao("data_extenso", "{{data_extenso hoje}}", "8 de dezembro de 2026"),
                        new Funcao("if", "{{#if contrato.fidelidade_meses}}...{{/if}}", "trecho só se houver valor"),
                        new Funcao("each", "{{#each itens}}{{descricao}}{{/each}}", "repete para cada item"),
                        new Funcao("manual", "{{manual.clausula_especial}}",
                                "campo livre preenchido em cada contrato")));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('modelos:editar')")
    ResponseEntity<ModeloResponse> criar(@Valid @RequestBody ModeloRequest r) {
        Modelo m = service.criar(r.nome(), r.descricao(), r.corpo());
        return ResponseEntity.created(URI.create("/api/v1/modelos/" + m.id()))
                .eTag(ContratoApi.etag(m.versao())).body(ModeloResponse.de(m));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('modelos:ler')")
    ResponseEntity<ModeloResponse> buscar(@PathVariable UUID id) {
        Modelo m = service.buscar(id);
        return ResponseEntity.ok().eTag(ContratoApi.etag(m.versao())).body(ModeloResponse.de(m));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('modelos:editar')")
    ResponseEntity<ModeloResponse> editar(@PathVariable UUID id, @RequestHeader("If-Match") String ifMatch,
                                          @Valid @RequestBody ModeloRequest r) {
        Modelo m = service.editar(id, ContratoApi.versao(ifMatch), r.nome(), r.descricao(), r.corpo());
        return ResponseEntity.ok().eTag(ContratoApi.etag(m.versao())).body(ModeloResponse.de(m));
    }

    @PostMapping("/{id}/acoes/publicar")
    @PreAuthorize("hasAuthority('modelos:editar')")
    ResponseEntity<ModeloResponse> publicar(@PathVariable UUID id, @RequestHeader("If-Match") String ifMatch) {
        Modelo m = service.publicar(id, ContratoApi.versao(ifMatch));
        return ResponseEntity.ok().eTag(ContratoApi.etag(m.versao())).body(ModeloResponse.de(m));
    }

    /** Pré-visualiza um corpo (ainda não salvo) com dados de exemplo. */
    @PostMapping("/pre-visualizacao")
    @PreAuthorize("hasAuthority('modelos:ler')")
    PreviaResponse preVisualizar(@Valid @RequestBody CorpoRequest r) {
        Previa p = service.preVisualizar(r.corpo());
        return new PreviaResponse(p.html(), p.pendencias());
    }

    record ModeloRequest(@NotBlank @Size(max = 150) String nome, @Size(max = 500) String descricao,
                         @NotBlank @Size(max = 500_000) String corpo) {
    }

    record CorpoRequest(@NotBlank @Size(max = 500_000) String corpo) {
    }

    record VersaoJson(UUID id, int numero, Instant publicadaEm, List<String> variaveisManuais) {

        static VersaoJson de(VersaoDoModelo v) {
            return new VersaoJson(v.id(), v.numero(), v.publicadaEm(), v.variaveisManuais());
        }
    }

    record ModeloResumo(UUID id, String nome, String descricao, Integer versaoPublicada, Instant publicadaEm,
                        boolean temRascunho, Instant atualizadoEm) {

        static ModeloResumo de(Modelo m) {
            var ultima = m.ultimaPublicada();
            return new ModeloResumo(m.id(), m.nome(), m.descricao(), ultima.map(VersaoDoModelo::numero).orElse(null),
                    ultima.map(VersaoDoModelo::publicadaEm).orElse(null), m.temRascunho(), m.atualizadoEm());
        }
    }

    record ModeloResponse(UUID id, String nome, String descricao, String corpo, boolean temRascunho,
                          List<VersaoJson> versoes, Instant atualizadoEm, long versao) {

        static ModeloResponse de(Modelo m) {
            return new ModeloResponse(m.id(), m.nome(), m.descricao(), m.corpoEmEdicao(), m.temRascunho(),
                    m.versoes().stream().map(VersaoJson::de).toList(), m.atualizadoEm(), m.versao());
        }
    }

    record VariavelJson(String nome, String descricao, String grupo, boolean obrigatoria) {

        static VariavelJson de(Variavel v) {
            return new VariavelJson(v.nome(), v.descricao(), v.grupo(), v.obrigatoria());
        }
    }

    record Funcao(String nome, String exemplo, String resultado) {
    }

    record CatalogoResponse(List<VariavelJson> variaveis, List<VariavelJson> camposDoItem, List<Funcao> funcoes) {
    }
}
