package br.com.performacloud.platform.core.configuracoes.internal.adaptadores.web;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.configuracoes.internal.aplicacao.IntegracoesService;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.CofreIndisponivelException;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.Integracao;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.IntegracaoDesconhecidaException;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.TipoIntegracao;

/** Configurações &gt; Integrações. Segredos entram por aqui, mas nunca saem: a resposta só diz se estão preenchidos. */
@RestController
@RequestMapping("/api/v1/configuracoes/integracoes")
class IntegracoesController {

    private final IntegracoesService service;

    IntegracoesController(IntegracoesService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('configuracoes:ler')")
    IntegracoesResponse listar() {
        return new IntegracoesResponse(service.cofreDisponivel(), service.todas().stream().map(this::resposta).toList());
    }

    @PutMapping("/{tipo}")
    @PreAuthorize("hasAuthority('configuracoes:editar')")
    ResponseEntity<IntegracaoResponse> salvar(@PathVariable String tipo, @RequestHeader("If-Match") String ifMatch,
                                              @RequestBody AlteracaoRequest body) {
        Integracao i = service.alterar(TipoIntegracao.de(tipo), ConfiguracoesController.versao(ifMatch),
                new Integracao.Alteracao(Boolean.TRUE.equals(body.ativa()), body.ambiente(), body.parametros(), body.segredos()));
        return ResponseEntity.ok().eTag("\"" + i.versao() + "\"").body(resposta(i));
    }

    @ExceptionHandler(IntegracaoDesconhecidaException.class)
    ProblemDetail desconhecida(IntegracaoDesconhecidaException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
        p.setTitle("Integração não encontrada");
        return p;
    }

    @ExceptionHandler(CofreIndisponivelException.class)
    ProblemDetail semCofre(CofreIndisponivelException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        p.setTitle("Chave de segredos ausente");
        return p;
    }

    private IntegracaoResponse resposta(Integracao i) {
        TipoIntegracao t = i.tipo();
        List<CampoResponse> campos = t.campos().stream().map(c -> c.segredo()
                        ? new CampoResponse(c.nome(), c.rotulo(), true, c.obrigatorio(), c.dica(), null,
                                i.segredos().containsKey(c.nome()), service.finalDoSegredo(i, c.nome()))
                        : new CampoResponse(c.nome(), c.rotulo(), false, c.obrigatorio(), c.dica(), i.parametros().get(c.nome()),
                                i.parametros().containsKey(c.nome()), null))
                .toList();
        return new IntegracaoResponse(t.name(), t.nome(), t.descricao(), i.ativa(), i.ambiente(), t.ambientes(), campos,
                i.configurada(), i.atualizadoEm(), i.versao());
    }

    /** @param segredos {@code null} mantém, {@code ""} apaga, texto troca */
    record AlteracaoRequest(Boolean ativa, String ambiente, Map<String, String> parametros, Map<String, String> segredos) {
    }

    record IntegracoesResponse(boolean cofreDisponivel, List<IntegracaoResponse> integracoes) {
    }

    record IntegracaoResponse(String tipo, String nome, String descricao, boolean ativa, String ambiente,
                              List<String> ambientes, List<CampoResponse> campos, boolean configurada, Instant atualizadoEm,
                              long versao) {
    }

    /** {@code valor} só para parâmetro; para segredo, {@code preenchido} e {@code final} (4 últimos caracteres). */
    record CampoResponse(String nome, String rotulo, boolean segredo, boolean obrigatorio, String dica, String valor,
                         boolean preenchido, String finalDoValor) {
    }
}
