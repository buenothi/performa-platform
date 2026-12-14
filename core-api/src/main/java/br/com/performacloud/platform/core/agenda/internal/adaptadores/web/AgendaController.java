package br.com.performacloud.platform.core.agenda.internal.adaptadores.web;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.performacloud.platform.core.agenda.EventoDeAgenda;
import br.com.performacloud.platform.core.agenda.internal.aplicacao.AgendaService;
import br.com.performacloud.platform.core.agenda.internal.dominio.AgendaException;
import br.com.performacloud.platform.core.agenda.internal.dominio.Conexao;
import br.com.performacloud.platform.core.agenda.internal.dominio.Provedor;
import br.com.performacloud.platform.core.agenda.internal.dominio.ProvedorDesconhecidoException;
import br.com.performacloud.platform.core.shared.TenantContext;

/**
 * Agenda de cada pessoa do time. Tudo vale para quem está logado (o {@code sub} do token): ninguém vê nem mexe na
 * agenda de outra pessoa. A volta do OAuth ({@code /retorno}) chega pelo BFF, com a sessão da pessoa, e termina num
 * redirecionamento para a tela {@code /agenda}.
 */
@RestController
@RequestMapping("/api/v1/agenda")
@PreAuthorize("hasAuthority('agenda:usar')")
class AgendaController {

    /** Tela do Service Manager para onde a volta do OAuth leva a pessoa. */
    static final String TELA = "/agenda";

    private final AgendaService service;

    AgendaController(AgendaService service) {
        this.service = service;
    }

    @GetMapping("/conexoes")
    ConexoesResponse conexoes() {
        return new ConexoesResponse(service.situacao(usuario()).stream()
                .map(s -> new ProvedorResponse(s.provedor().name(), s.provedor().nome(), s.disponivel(),
                        s.enderecoDeRetorno(), s.conexao().map(AgendaController::conexao).orElse(null)))
                .toList());
    }

    @PostMapping("/conexoes/{provedor}")
    AutorizacaoResponse conectar(@PathVariable String provedor) {
        return new AutorizacaoResponse(service.conectar(usuario(), Provedor.de(provedor)));
    }

    @DeleteMapping("/conexoes/{provedor}")
    ResponseEntity<Void> desconectar(@PathVariable String provedor) {
        service.desconectar(usuario(), Provedor.de(provedor));
        return ResponseEntity.noContent().build();
    }

    /**
     * Volta do Google ou da Microsoft. Nunca responde erro em JSON: a pessoa está navegando, então sempre volta para
     * {@code /agenda} com {@code conexao=ok} ou {@code conexao=erro&motivo=...} (um código, não texto livre).
     */
    @GetMapping("/retorno/{provedor}")
    ResponseEntity<Void> retorno(@PathVariable String provedor, @RequestParam(required = false) String code,
                                 @RequestParam(required = false) String state, @RequestParam(required = false) String error) {
        UriComponentsBuilder destino = UriComponentsBuilder.fromPath(TELA);
        try {
            Provedor p = Provedor.de(provedor);
            destino.queryParam("provedor", p.caminho());
            if (error != null) {
                // access_denied: a pessoa clicou em Cancelar na tela do provedor.
                destino.queryParam("conexao", "erro").queryParam("motivo", "access_denied".equals(error) ? "CANCELADA" : "RECUSADA");
            } else {
                service.concluir(usuario(), p, state, code);
                destino.queryParam("conexao", "ok");
            }
        } catch (AgendaException e) {
            destino.queryParam("conexao", "erro").queryParam("motivo", e.motivo().name());
        } catch (ProvedorDesconhecidoException e) {
            destino.queryParam("conexao", "erro").queryParam("motivo", "NAO_CONFIGURADA");
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(destino.build().toUriString())).build();
    }

    @GetMapping("/eventos")
    EventosResponse eventos(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant de,
                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant ate) {
        AgendaService.Consulta c = service.consultar(usuario(), de, ate);
        return new EventosResponse(c.de(), c.ate(), c.eventos(), c.avisos().stream()
                .map(a -> new AvisoResponse(a.provedor().name(), a.conta(), a.motivo().name(), a.mensagem()))
                .toList());
    }

    @ExceptionHandler(AgendaException.class)
    ProblemDetail falha(AgendaException e) {
        HttpStatus status = switch (e.motivo()) {
            case NAO_CONFIGURADA, RECONECTAR -> HttpStatus.CONFLICT;
            case NAO_CONECTADA -> HttpStatus.NOT_FOUND;
            case AUTORIZACAO_INVALIDA -> HttpStatus.BAD_REQUEST;
            case INDISPONIVEL -> HttpStatus.BAD_GATEWAY;
        };
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        p.setTitle("Agenda");
        p.setProperty("motivo", e.motivo().name());
        return p;
    }

    @ExceptionHandler(ProvedorDesconhecidoException.class)
    ProblemDetail desconhecido(ProvedorDesconhecidoException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
        p.setTitle("Agenda não encontrada");
        return p;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalido(IllegalArgumentException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        p.setTitle("Dados inválidos");
        return p;
    }

    private static String usuario() {
        return TenantContext.exigir().usuarioId();
    }

    private static ConexaoResponse conexao(Conexao c) {
        return new ConexaoResponse(c.conta(), c.situacao().name(), c.conectadaEm());
    }

    record ConexoesResponse(List<ProvedorResponse> provedores) {
    }

    /**
     * @param disponivel        o administrador já ligou a integração do provedor
     * @param enderecoDeRetorno o que cadastrar no app OAuth do provedor (mostrado ao administrador)
     */
    record ProvedorResponse(String provedor, String nome, boolean disponivel, String enderecoDeRetorno,
                            ConexaoResponse conexao) {
    }

    /** @param situacao {@code ATIVA} ou {@code RECONECTAR} */
    record ConexaoResponse(String conta, String situacao, Instant conectadaEm) {
    }

    record AutorizacaoResponse(String url) {
    }

    record EventosResponse(Instant de, Instant ate, List<EventoDeAgenda> eventos, List<AvisoResponse> avisos) {
    }

    record AvisoResponse(String provedor, String conta, String motivo, String mensagem) {
    }
}
