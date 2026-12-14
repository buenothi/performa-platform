package br.com.performacloud.platform.core.clientes.internal.adaptadores.web;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.EmpresaService;
import br.com.performacloud.platform.core.clientes.internal.dominio.DadosCadastrais;
import br.com.performacloud.platform.core.clientes.internal.dominio.Empresa;
import br.com.performacloud.platform.core.clientes.internal.dominio.Endereco;
import br.com.performacloud.platform.core.clientes.internal.dominio.Estagio;
import br.com.performacloud.platform.core.clientes.internal.dominio.Origem;
import br.com.performacloud.platform.core.clientes.internal.dominio.Porte;
import br.com.performacloud.platform.core.clientes.internal.dominio.Segmento;
import br.com.performacloud.platform.core.clientes.internal.dominio.TipoEndereco;
import br.com.performacloud.platform.core.clientes.internal.dominio.TipoPessoa;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Empresas, visão do time Performa (Service Manager). */
@RestController
@RequestMapping("/api/v1/empresas")
class EmpresaController {

    private final EmpresaService service;

    EmpresaController(EmpresaService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('clientes:ler')")
    List<EmpresaResponse> listar(@RequestParam(required = false) Estagio estagio,
                                 @RequestParam(required = false) @Size(max = 100) String busca,
                                 @RequestParam(required = false) @Min(1) @Max(200) Integer limite) {
        return service.listar(estagio, busca, limite).stream().map(EmpresaResponse::de).toList();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('clientes:criar')")
    ResponseEntity<EmpresaResponse> criar(@Valid @RequestBody EmpresaRequest request) {
        Empresa empresa = service.criar(request.documento(), request.dados().paraDominio());
        return ResponseEntity.created(URI.create("/api/v1/empresas/" + empresa.id()))
                .eTag(etag(empresa))
                .body(EmpresaResponse.de(empresa));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('clientes:ler')")
    ResponseEntity<EmpresaResponse> buscar(@PathVariable UUID id) {
        Empresa empresa = service.buscar(id);
        return ResponseEntity.ok().eTag(etag(empresa)).body(EmpresaResponse.de(empresa));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('clientes:editar')")
    ResponseEntity<EmpresaResponse> atualizar(@PathVariable UUID id,
                                              @RequestHeader("If-Match") String ifMatch,
                                              @Valid @RequestBody DadosCadastraisRequest request) {
        Empresa empresa = service.atualizar(id, versao(ifMatch), request.paraDominio());
        return ResponseEntity.ok().eTag(etag(empresa)).body(EmpresaResponse.de(empresa));
    }

    /** Transição de estágio é ação explícita, não um campo do PUT. */
    @PostMapping("/{id}/acoes/mudar-estagio")
    @PreAuthorize("hasAuthority('clientes:editar')")
    ResponseEntity<EmpresaResponse> mudarEstagio(@PathVariable UUID id,
                                                 @RequestHeader("If-Match") String ifMatch,
                                                 @Valid @RequestBody MudancaEstagioRequest request) {
        Empresa empresa = service.mudarEstagio(id, versao(ifMatch), request.estagio(), request.motivo());
        return ResponseEntity.ok().eTag(etag(empresa)).body(EmpresaResponse.de(empresa));
    }

    /** Pessoa do time que cuida da empresa; {@code responsavelId} null tira o responsável. */
    @PutMapping("/{id}/responsavel")
    @PreAuthorize("hasAuthority('clientes:editar')")
    ResponseEntity<EmpresaResponse> definirResponsavel(@PathVariable UUID id,
                                                       @RequestHeader("If-Match") String ifMatch,
                                                       @Valid @RequestBody ResponsavelRequest request) {
        Empresa empresa = service.definirResponsavel(id, versao(ifMatch), request.responsavelId());
        return ResponseEntity.ok().eTag(etag(empresa)).body(EmpresaResponse.de(empresa));
    }

    static String etag(Empresa empresa) {
        return "\"" + empresa.versao() + "\"";
    }

    static long versao(String ifMatch) {
        try {
            return Long.parseLong(ifMatch.replace("W/", "").replace("\"", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("If-Match inválido");
        }
    }

    /** Criação: o documento mais os dados cadastrais, no mesmo nível do JSON. */
    record EmpresaRequest(
            @NotBlank String documento,
            @NotBlank @Size(max = 200) String razaoSocial,
            @Size(max = 200) String nomeFantasia,
            @Size(max = 20) String inscricaoEstadual,
            @Size(max = 20) String inscricaoMunicipal,
            Segmento segmento,
            Porte porte,
            @Min(0) Integer qtdUsuarios,
            Origem origem,
            @Valid @Size(max = 3) List<EnderecoRequest> enderecos) {

        DadosCadastraisRequest dados() {
            return new DadosCadastraisRequest(razaoSocial, nomeFantasia, inscricaoEstadual, inscricaoMunicipal,
                    segmento, porte, qtdUsuarios, origem, enderecos);
        }
    }

    record DadosCadastraisRequest(
            @NotBlank @Size(max = 200) String razaoSocial,
            @Size(max = 200) String nomeFantasia,
            @Size(max = 20) String inscricaoEstadual,
            @Size(max = 20) String inscricaoMunicipal,
            Segmento segmento,
            Porte porte,
            @Min(0) Integer qtdUsuarios,
            Origem origem,
            @Valid @Size(max = 3) List<EnderecoRequest> enderecos) {

        DadosCadastrais paraDominio() {
            return new DadosCadastrais(razaoSocial, nomeFantasia, inscricaoEstadual, inscricaoMunicipal, segmento,
                    porte, qtdUsuarios, origem,
                    enderecos == null ? List.of() : enderecos.stream().map(EnderecoRequest::paraDominio).toList());
        }
    }

    record EnderecoRequest(
            @NotNull TipoEndereco tipo,
            @NotBlank @Size(max = 9) String cep,
            @NotBlank @Size(max = 200) String logradouro,
            @NotBlank @Size(max = 20) String numero,
            @Size(max = 100) String complemento,
            @Size(max = 100) String bairro,
            @NotBlank @Size(max = 100) String municipio,
            @Size(max = 7) String codigoIbge,
            @NotBlank @Size(min = 2, max = 2) String uf) {

        Endereco paraDominio() {
            return new Endereco(tipo, cep, logradouro, numero, complemento, bairro, municipio, codigoIbge, uf);
        }
    }

    record MudancaEstagioRequest(@NotNull Estagio estagio, @Size(max = 1000) String motivo) {
    }

    /** Endereço na resposta: o mesmo formato da entrada. */
    record ResponsavelRequest(@Size(max = 64) String responsavelId) {
    }

    record EnderecoJson(TipoEndereco tipo, String cep, String logradouro, String numero, String complemento,
                        String bairro, String municipio, String codigoIbge, String uf) {

        static EnderecoJson de(Endereco e) {
            return new EnderecoJson(e.tipo(), e.cep(), e.logradouro(), e.numero(), e.complemento(), e.bairro(),
                    e.municipio(), e.codigoIbge(), e.uf());
        }
    }

    record EmpresaResponse(UUID id, TipoPessoa tipoPessoa, String documento, String razaoSocial, String nomeFantasia,
                           String inscricaoEstadual, String inscricaoMunicipal, Segmento segmento, Porte porte,
                           Integer qtdUsuarios, Origem origem, Estagio estagio, String responsavelId,
                           List<EnderecoJson> enderecos, Instant criadoEm, Instant atualizadoEm, long versao) {

        static EmpresaResponse de(Empresa e) {
            return new EmpresaResponse(e.id(), e.tipoPessoa(), e.documento(), e.razaoSocial(),
                    e.nomeFantasia(), e.inscricaoEstadual(), e.inscricaoMunicipal(), e.segmento(),
                    e.porte(), e.qtdUsuarios(), e.origem(), e.estagio(), e.responsavelId(), e.enderecos().stream().map(EnderecoJson::de).toList(),
                    e.criadoEm(), e.atualizadoEm(), e.versao());
        }

        /** O cliente não vê a origem nem o responsável, que são informação interna da Performa. */
        static EmpresaResponse paraCliente(Empresa e) {
            EmpresaResponse r = de(e);
            return new EmpresaResponse(r.id(), r.tipoPessoa(), r.documento(), r.razaoSocial(), r.nomeFantasia(),
                    r.inscricaoEstadual(), r.inscricaoMunicipal(), r.segmento(), r.porte(), r.qtdUsuarios(), null,
                    r.estagio(), null, r.enderecos(), r.criadoEm(), r.atualizadoEm(), r.versao());
        }
    }
}
