package br.com.performacloud.platform.core.arquivos.internal.adaptadores.web;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.core.arquivos.internal.aplicacao.ArquivosService;
import br.com.performacloud.platform.core.arquivos.internal.aplicacao.MigracaoDeArquivos;
import br.com.performacloud.platform.core.arquivos.internal.dominio.ConfiguracaoDoArmazenamento;
import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;
import br.com.performacloud.platform.core.arquivos.internal.dominio.DestinoIndisponivelException;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/**
 * Configurações &gt; Armazenamento: onde guardar os arquivos novos, testar um destino e mover os antigos. As
 * credenciais de cada destino ficam em Configurações &gt; Integrações.
 */
@RestController
@RequestMapping("/api/v1/configuracoes/armazenamento")
class ArmazenamentoController {

    private final ArquivosService arquivos;
    private final MigracaoDeArquivos migracao;

    ArmazenamentoController(ArquivosService arquivos, MigracaoDeArquivos migracao) {
        this.arquivos = arquivos;
        this.migracao = migracao;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('configuracoes:ler')")
    ResponseEntity<ArmazenamentoResponse> buscar() {
        return resposta(arquivos.configuracao());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('configuracoes:editar')")
    ResponseEntity<ArmazenamentoResponse> alterar(@RequestHeader("If-Match") String ifMatch,
                                                  @RequestBody AlteracaoRequest body) {
        if (body == null || body.destino() == null) {
            throw new IllegalArgumentException("Escolha o destino");
        }
        if (migracao.situacao().emAndamento()) {
            throw new IllegalStateException("Espere a migração em andamento terminar para trocar o destino");
        }
        return resposta(arquivos.alterarDestino(Destino.de(body.destino()), versao(ifMatch)));
    }

    @PostMapping("/testar")
    @PreAuthorize("hasAuthority('configuracoes:editar')")
    ResponseEntity<Void> testar(@RequestBody AlteracaoRequest body) {
        if (body == null || body.destino() == null) {
            throw new IllegalArgumentException("Escolha o destino");
        }
        arquivos.testar(Destino.de(body.destino()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/migracao")
    @PreAuthorize("hasAuthority('configuracoes:editar')")
    ResponseEntity<MigracaoDeArquivos.Situacao> migrar() {
        return ResponseEntity.accepted().body(migracao.iniciar(TenantContext.exigir().usuarioId()));
    }

    @ExceptionHandler(DestinoIndisponivelException.class)
    ProblemDetail indisponivel(DestinoIndisponivelException e) {
        return problema(HttpStatus.UNPROCESSABLE_CONTENT, "Destino indisponível", e.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail ocupado(IllegalStateException e) {
        return problema(HttpStatus.CONFLICT, "Migração em andamento", e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalido(IllegalArgumentException e) {
        return problema(HttpStatus.BAD_REQUEST, "Dados inválidos", e.getMessage());
    }

    @ExceptionHandler(VersaoDesatualizadaException.class)
    ProblemDetail conflitoDeVersao() {
        return problema(HttpStatus.PRECONDITION_FAILED, "Versão desatualizada",
                "Outra pessoa mudou o armazenamento enquanto você editava. Recarregue e tente de novo.");
    }

    private ResponseEntity<ArmazenamentoResponse> resposta(ConfiguracaoDoArmazenamento c) {
        Map<Destino, Boolean> disponiveis = arquivos.disponiveis();
        Map<Destino, Long> contagem = arquivos.contarPorDestino();
        List<DestinoResponse> destinos = Arrays.stream(Destino.values())
                .map(d -> new DestinoResponse(d.name(), d.nome(), d.integracao().orElse(null), disponiveis.get(d),
                        contagem.get(d)))
                .toList();
        long foraDoDestino = contagem.entrySet().stream().filter(e -> e.getKey() != c.destino())
                .mapToLong(Map.Entry::getValue).sum();
        return ResponseEntity.ok().eTag("\"" + c.versao() + "\"")
                .body(new ArmazenamentoResponse(c.destino().name(), c.versao(), c.atualizadoEm(), c.atualizadoPor(),
                        destinos, foraDoDestino, migracao.situacao()));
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

    record AlteracaoRequest(String destino) {
    }

    /** {@code integracao}: tipo em Configurações &gt; Integrações com as credenciais ({@code null} no banco). */
    record DestinoResponse(String destino, String nome, String integracao, boolean disponivel, long arquivos) {
    }

    /** {@code foraDoDestino}: arquivos em outro destino que a migração pode mover. */
    record ArmazenamentoResponse(String destino, long versao, Instant atualizadoEm, String atualizadoPor,
                                 List<DestinoResponse> destinos, long foraDoDestino,
                                 MigracaoDeArquivos.Situacao migracao) {
    }
}
