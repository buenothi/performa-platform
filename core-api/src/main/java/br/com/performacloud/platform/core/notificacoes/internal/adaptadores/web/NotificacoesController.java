package br.com.performacloud.platform.core.notificacoes.internal.adaptadores.web;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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

import br.com.performacloud.platform.core.configuracoes.Integracoes;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.AlertasService;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.FilaDeEnvios;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.LembreteService;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.Mensageiro;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.AlertaDesconhecidoException;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Canal;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Destino;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Envio;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.EnvioNaoEncontradoException;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Lembrete;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.LembreteNaoEncontradoException;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.RegraDeAlerta;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.TipoDeAlerta;

/** Configurações &gt; Alertas (regras, teste de canal, histórico de envios) e lembretes do time. */
@RestController
@RequestMapping("/api/v1/notificacoes")
class NotificacoesController {

    private final AlertasService alertas;
    private final FilaDeEnvios fila;
    private final LembreteService lembretes;
    private final Integracoes integracoes;

    NotificacoesController(AlertasService alertas, FilaDeEnvios fila, LembreteService lembretes, Integracoes integracoes) {
        this.alertas = alertas;
        this.fila = fila;
        this.lembretes = lembretes;
        this.integracoes = integracoes;
    }

    // ---- Alertas ----

    @GetMapping("/alertas")
    @PreAuthorize("hasAuthority('configuracoes:ler')")
    AlertasResponse alertas() {
        return new AlertasResponse(canais(), alertas.regras().stream().map(RegraResponse::de).toList());
    }

    /** Canais e se a integração de cada um está ligada (para a tela avisar antes de escolher um canal desligado). */
    @GetMapping("/canais")
    @PreAuthorize("hasAuthority('lembretes:usar')")
    List<CanalResponse> canais() {
        return Arrays.stream(Canal.values())
                .map(c -> new CanalResponse(c.name(), c.nome(), c.exigeDestinatario(), integracoes.ativa(c.name()).isPresent()))
                .toList();
    }

    @PutMapping("/alertas/{tipo}")
    @PreAuthorize("hasAuthority('configuracoes:editar')")
    ResponseEntity<RegraResponse> alterar(@PathVariable String tipo, @RequestHeader("If-Match") String ifMatch,
                                          @RequestBody RegraRequest body) {
        List<Destino> destinos = body.destinos() == null ? List.of()
                : body.destinos().stream().map(d -> Destino.de(d.canal(), d.para())).toList();
        RegraDeAlerta r = alertas.alterar(TipoDeAlerta.de(tipo), versao(ifMatch), Boolean.TRUE.equals(body.ativa()),
                body.dias(), destinos);
        return ResponseEntity.ok().eTag("\"" + r.versao() + "\"").body(RegraResponse.de(r));
    }

    /** Manda uma mensagem de teste na hora, sem fila. Erro do canal volta como 502 com a resposta dele. */
    @PostMapping("/teste")
    @PreAuthorize("hasAuthority('configuracoes:editar')")
    ResponseEntity<Void> testar(@RequestBody DestinoRequest body, @AuthenticationPrincipal Jwt jwt) {
        fila.testar(Destino.de(body.canal(), body.para()), jwt == null ? null : jwt.getClaimAsString("name"));
        return ResponseEntity.noContent().build();
    }

    // ---- Envios ----

    @GetMapping("/envios")
    @PreAuthorize("hasAuthority('configuracoes:ler')")
    List<EnvioResponse> envios(@RequestParam(required = false) String status, @RequestParam(defaultValue = "50") int limite) {
        Envio.Status s;
        try {
            s = status == null || status.isBlank() ? null : Envio.Status.valueOf(status.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Status inválido: use PENDENTE, ENVIADO ou FALHOU");
        }
        return fila.recentes(s, limite).stream().map(EnvioResponse::de).toList();
    }

    @PostMapping("/envios/{id}/reenviar")
    @PreAuthorize("hasAuthority('configuracoes:editar')")
    EnvioResponse reenviar(@PathVariable UUID id) {
        return EnvioResponse.de(fila.reenviar(id));
    }

    // ---- Lembretes ----

    @GetMapping("/lembretes")
    @PreAuthorize("hasAuthority('lembretes:usar')")
    List<LembreteResponse> lembretes(@RequestParam(required = false) UUID empresaId,
                                     @RequestParam(defaultValue = "false") boolean agendados) {
        return lembretes.listar(empresaId, agendados).stream().map(LembreteResponse::de).toList();
    }

    @PostMapping("/lembretes")
    @PreAuthorize("hasAuthority('lembretes:usar')")
    ResponseEntity<LembreteResponse> criar(@RequestBody LembreteRequest body, @AuthenticationPrincipal Jwt jwt) {
        Lembrete l = lembretes.criar(body.empresaId(), body.texto(), body.quando(), Destino.de(body.canal(), body.para()),
                jwt == null ? null : jwt.getClaimAsString("name"));
        return ResponseEntity.status(HttpStatus.CREATED).body(LembreteResponse.de(l));
    }

    @PostMapping("/lembretes/{id}/cancelar")
    @PreAuthorize("hasAuthority('lembretes:usar')")
    LembreteResponse cancelar(@PathVariable UUID id) {
        return LembreteResponse.de(lembretes.cancelar(id));
    }

    // ---- Erros ----

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalido(IllegalArgumentException e) {
        return problema(HttpStatus.BAD_REQUEST, "Dados inválidos", e.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail estado(IllegalStateException e) {
        return problema(HttpStatus.CONFLICT, "Não é possível", e.getMessage());
    }

    @ExceptionHandler(Mensageiro.FalhaNoEnvio.class)
    ProblemDetail falha(Mensageiro.FalhaNoEnvio e) {
        return problema(HttpStatus.BAD_GATEWAY, "O canal não aceitou a mensagem", e.getMessage());
    }

    @ExceptionHandler({AlertaDesconhecidoException.class, EnvioNaoEncontradoException.class, LembreteNaoEncontradoException.class})
    ProblemDetail naoEncontrado(RuntimeException e) {
        return problema(HttpStatus.NOT_FOUND, "Não encontrado", e.getMessage());
    }

    @ExceptionHandler(VersaoDesatualizadaException.class)
    ProblemDetail versao() {
        return problema(HttpStatus.PRECONDITION_FAILED, "Versão desatualizada",
                "Outra pessoa alterou este alerta enquanto você editava. Recarregue e tente de novo.");
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detalhe);
        p.setTitle(titulo);
        return p;
    }

    private static long versao(String ifMatch) {
        try {
            return Long.parseLong(ifMatch.replace("W/", "").replace("\"", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("If-Match inválido");
        }
    }

    // ---- Corpos ----

    record DestinoRequest(String canal, String para) {
    }

    record RegraRequest(Boolean ativa, Integer dias, List<DestinoRequest> destinos) {
    }

    record LembreteRequest(UUID empresaId, String texto, Instant quando, String canal, String para) {
    }

    record CanalResponse(String canal, String nome, boolean exigeDestinatario, boolean integracaoAtiva) {
    }

    record AlertasResponse(List<CanalResponse> canais, List<RegraResponse> regras) {
    }

    record DestinoResponse(String canal, String para, String descricao) {

        static DestinoResponse de(Destino d) {
            return new DestinoResponse(d.canal().name(), d.para(), d.descricao());
        }
    }

    record RegraResponse(String tipo, String nome, String descricao, boolean diario, boolean usaDias, boolean ativa,
                         Integer dias, List<DestinoResponse> destinos, Instant atualizadoEm, long versao) {

        static RegraResponse de(RegraDeAlerta r) {
            TipoDeAlerta t = r.tipo();
            return new RegraResponse(t.name(), t.nome(), t.descricao(), t.diario(), t.usaDias(), r.ativa(), r.dias(),
                    r.destinos().stream().map(DestinoResponse::de).toList(), r.atualizadoEm(), r.versao());
        }
    }

    /** O número de WhatsApp sai mascarado no histórico ({@code destino}). */
    record EnvioResponse(UUID id, String origem, String canal, String destino, String titulo, String texto, String link,
                         String status, int tentativas, Instant proximaTentativa, String ultimoErro, Instant criadoEm,
                         Instant enviadoEm) {

        static EnvioResponse de(Envio e) {
            return new EnvioResponse(e.id(), e.origem(), e.destino().canal().name(), e.destino().descricao(),
                    e.mensagem().titulo(), e.mensagem().texto(), e.mensagem().link(), e.status().name(), e.tentativas(),
                    e.proximaTentativa(), e.ultimoErro(), e.criadoEm(), e.enviadoEm());
        }
    }

    record LembreteResponse(UUID id, UUID empresaId, String texto, Instant quando, DestinoResponse destino, String status,
                            String criadoPorNome, Instant criadoEm, Instant disparadoEm) {

        static LembreteResponse de(Lembrete l) {
            return new LembreteResponse(l.id(), l.empresaId(), l.texto(), l.quando(), DestinoResponse.de(l.destino()),
                    l.status().name(), l.criadoPorNome(), l.criadoEm(), l.disparadoEm());
        }
    }
}
