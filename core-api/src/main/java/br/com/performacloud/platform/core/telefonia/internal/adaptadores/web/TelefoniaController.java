package br.com.performacloud.platform.core.telefonia.internal.adaptadores.web;

import java.time.Instant;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.telefonia.internal.aplicacao.TelefoniaService;
import br.com.performacloud.platform.core.telefonia.internal.dominio.Ramal;
import br.com.performacloud.platform.core.telefonia.internal.dominio.RamalEmUsoException;
import br.com.performacloud.platform.core.telefonia.internal.dominio.RamalNaoEncontradoException;
import br.com.performacloud.platform.core.telefonia.internal.dominio.TelefoniaIndisponivelException;

/**
 * Telefonia: ramais do time (Configurações &gt; Telefonia, só administrador) e a linha de quem está logado, que o
 * softphone usa para se registrar na central.
 */
@RestController
@RequestMapping("/api/v1/telefonia")
class TelefoniaController {

    private final TelefoniaService service;

    TelefoniaController(TelefoniaService service) {
        this.service = service;
    }

    @GetMapping("/ramais")
    @PreAuthorize("hasAuthority('configuracoes:ler')")
    RamaisResponse listar() {
        return new RamaisResponse(service.centralLigada(), service.cofreDisponivel(),
                service.listar().stream().map(RamalResponse::de).toList());
    }

    /** Sem {@code If-Match}: cria. Com ele: altera a versão informada. */
    @PutMapping("/ramais/{usuarioId}")
    @PreAuthorize("hasAuthority('configuracoes:editar')")
    ResponseEntity<RamalResponse> salvar(@PathVariable String usuarioId,
                                         @RequestHeader(value = "If-Match", required = false) String ifMatch,
                                         @RequestBody RamalRequest body) {
        Ramal r = service.salvar(usuarioId, ifMatch == null ? null : versao(ifMatch),
                new Ramal.Dados(body.numero(), body.usuarioSip(), body.nomeExibicao(), Boolean.TRUE.equals(body.ativo())),
                body.senha());
        return ResponseEntity.ok().eTag("\"" + r.versao() + "\"").body(RamalResponse.de(r));
    }

    @DeleteMapping("/ramais/{usuarioId}")
    @PreAuthorize("hasAuthority('configuracoes:editar')")
    ResponseEntity<Void> remover(@PathVariable String usuarioId) {
        service.remover(usuarioId);
        return ResponseEntity.noContent().build();
    }

    /** Contém a senha SIP da própria pessoa: não vai para cache nem para outra pessoa. */
    @GetMapping("/minha-linha")
    @PreAuthorize("hasAuthority('telefonia:usar')")
    ResponseEntity<LinhaResponse> minhaLinha() {
        TelefoniaService.Linha l = service.minhaLinha();
        List<IceResponse> ice = l.central().servidoresIce().stream()
                .map(s -> new IceResponse(s.url(), s.usuario(), s.senha())).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new LinhaResponse(l.central().servidorWss(), l.central().dominioSip(), l.central().prefixoExterno(), ice, l.numero(), l.usuarioSip(),
                        l.nomeExibicao(), l.senha()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalido(IllegalArgumentException e) {
        return problema(HttpStatus.BAD_REQUEST, "Dados inválidos", e.getMessage());
    }

    @ExceptionHandler(TelefoniaIndisponivelException.class)
    ProblemDetail indisponivel(TelefoniaIndisponivelException e) {
        return problema(HttpStatus.CONFLICT, "Telefonia indisponível", e.getMessage());
    }

    @ExceptionHandler(RamalEmUsoException.class)
    ProblemDetail emUso(RamalEmUsoException e) {
        return problema(HttpStatus.CONFLICT, "Ramal em uso", e.getMessage());
    }

    @ExceptionHandler(RamalNaoEncontradoException.class)
    ProblemDetail naoEncontrado(RamalNaoEncontradoException e) {
        return problema(HttpStatus.NOT_FOUND, "Ramal não encontrado", e.getMessage());
    }

    @ExceptionHandler(VersaoDesatualizadaException.class)
    ProblemDetail versao() {
        return problema(HttpStatus.PRECONDITION_FAILED, "Versão desatualizada",
                "Outra pessoa alterou este ramal enquanto você editava. Recarregue e tente de novo.");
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

    /** {@code senha}: vazia ou ausente mantém a gravada. */
    record RamalRequest(String numero, String usuarioSip, String nomeExibicao, Boolean ativo, String senha) {
    }

    record RamaisResponse(boolean centralLigada, boolean cofreDisponivel, List<RamalResponse> ramais) {
    }

    record RamalResponse(String usuarioId, String numero, String usuarioSip, String nomeExibicao, boolean ativo,
                         boolean temSenha, Instant atualizadoEm, long versao) {

        static RamalResponse de(Ramal r) {
            return new RamalResponse(r.usuarioId(), r.numero(), r.usuarioSip(), r.nomeExibicao(), r.ativo(), r.temSenha(),
                    r.atualizadoEm(), r.versao());
        }
    }

    /** No formato do {@code RTCIceServer} do navegador. */
    record IceResponse(String urls, String username, String credential) {
    }

    record LinhaResponse(String servidorWss, String dominioSip, String prefixoExterno, List<IceResponse> servidoresIce, String ramal,
                         String usuarioSip, String nomeExibicao, String senha) {
    }
}
