package br.com.performacloud.platform.core.catalogo.internal.adaptadores.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.catalogo.internal.aplicacao.CatalogoService;
import br.com.performacloud.platform.core.catalogo.internal.dominio.CodigoEmUsoException;
import br.com.performacloud.platform.core.catalogo.internal.dominio.Servico;
import br.com.performacloud.platform.core.catalogo.internal.dominio.ServicoNaoEncontradoException;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Serviços oferecidos e preços (Configurações &gt; Serviços e preços; itens do contrato). */
@RestController
@RequestMapping("/api/v1/catalogo/servicos")
class CatalogoController {

    private final CatalogoService service;

    CatalogoController(CatalogoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalogo:ler')")
    List<ServicoResponse> listar(@RequestParam(defaultValue = "false") boolean ativos) {
        return service.listar(ativos).stream().map(ServicoResponse::de).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('catalogo:ler')")
    ResponseEntity<ServicoResponse> buscar(@PathVariable UUID id) {
        Servico s = service.buscar(id);
        return ResponseEntity.ok().eTag(etag(s)).body(ServicoResponse.de(s));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('catalogo:editar')")
    ResponseEntity<ServicoResponse> criar(@RequestBody ServicoRequest request) {
        Servico s = service.criar(request.paraDominio());
        return ResponseEntity.created(URI.create("/api/v1/catalogo/servicos/" + s.id())).eTag(etag(s))
                .body(ServicoResponse.de(s));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('catalogo:editar')")
    ResponseEntity<ServicoResponse> atualizar(@PathVariable UUID id, @RequestHeader("If-Match") String ifMatch,
                                              @RequestBody ServicoRequest request) {
        Servico s = service.atualizar(id, versao(ifMatch), request.paraDominio());
        return ResponseEntity.ok().eTag(etag(s)).body(ServicoResponse.de(s));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalido(IllegalArgumentException e) {
        return problema(HttpStatus.BAD_REQUEST, "Dados inválidos", e.getMessage());
    }

    @ExceptionHandler(ServicoNaoEncontradoException.class)
    ProblemDetail naoEncontrado(ServicoNaoEncontradoException e) {
        return problema(HttpStatus.NOT_FOUND, "Serviço não encontrado", e.getMessage());
    }

    @ExceptionHandler(CodigoEmUsoException.class)
    ProblemDetail codigo(CodigoEmUsoException e) {
        return problema(HttpStatus.CONFLICT, "Código em uso", e.getMessage());
    }

    @ExceptionHandler(VersaoDesatualizadaException.class)
    ProblemDetail versao() {
        return problema(HttpStatus.PRECONDITION_FAILED, "Versão desatualizada",
                "Outra pessoa alterou este serviço enquanto você editava. Recarregue e tente de novo.");
    }

    private static String etag(Servico s) {
        return "\"" + s.versao() + "\"";
    }

    private static long versao(String ifMatch) {
        try {
            return Long.parseLong(ifMatch.replace("W/", "").replace("\"", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("If-Match inválido");
        }
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detalhe);
        p.setTitle(titulo);
        return p;
    }

    record ServicoRequest(String codigo, String nome, String descricao, String cobranca, BigDecimal valorMensal,
                          BigDecimal valorImplantacao, Boolean ativo, Integer ordem) {

        Servico.Dados paraDominio() {
            Servico.Cobranca c;
            try {
                c = cobranca == null ? null : Servico.Cobranca.valueOf(cobranca);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Cobrança inválida: use MENSAL ou POR_USUARIO");
            }
            return new Servico.Dados(codigo, nome, descricao, c, valorMensal, valorImplantacao,
                    ativo == null || ativo, ordem == null ? 0 : ordem);
        }
    }

    record ServicoResponse(UUID id, String codigo, String nome, String descricao, String cobranca, BigDecimal valorMensal,
                           BigDecimal valorImplantacao, boolean ativo, int ordem, Instant atualizadoEm, long versao) {

        static ServicoResponse de(Servico s) {
            return new ServicoResponse(s.id(), s.codigo(), s.nome(), s.descricao(), s.cobranca().name(), s.valorMensal(),
                    s.valorImplantacao(), s.ativo(), s.ordem(), s.atualizadoEm(), s.versao());
        }
    }
}
