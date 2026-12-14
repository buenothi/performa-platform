package br.com.performacloud.platform.core.arquivos.internal.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;
import br.com.performacloud.platform.core.arquivos.internal.dominio.RegistroDoArquivo;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * Move para o destino atual os arquivos que ficaram em outro (os PDFs que estavam no banco, os que caíram no banco
 * porque o destino falhou). Um arquivo por vez: lê da origem, grava no destino, lê de volta e confere o hash, aponta
 * o índice para a cópia nova e só então apaga a antiga. Roda em segundo plano, uma migração por vez.
 */
@Component
public class MigracaoDeArquivos {

    private static final Logger LOG = LoggerFactory.getLogger(MigracaoDeArquivos.class);
    private static final TenantContext SISTEMA = new TenantContext(new UUID(0, 0), TipoTenant.OPERADOR, "sistema");
    private static final int LOTE = 20;

    /** Como está (ou como terminou) a última migração desde que a Core API subiu. */
    public record Situacao(boolean emAndamento, Destino destino, int total, int movidos, int falhas, String ultimaFalha,
                           Instant iniciadaEm, Instant terminadaEm, String iniciadaPor) {

        static Situacao nenhuma() {
            return new Situacao(false, null, 0, 0, 0, null, null, null, null);
        }
    }

    private final ArquivosService arquivos;
    private final Clock clock;
    private final AtomicReference<Situacao> situacao = new AtomicReference<>(Situacao.nenhuma());

    MigracaoDeArquivos(ArquivosService arquivos, Clock clock) {
        this.arquivos = arquivos;
        this.clock = clock;
    }

    public Situacao situacao() {
        return situacao.get();
    }

    /** Começa a migrar para o destino atual e volta na hora; acompanhe por {@link #situacao()}. */
    public Situacao iniciar(String usuario) {
        Destino alvo = arquivos.configuracao().destino();
        long total = arquivos.contarPorDestino().entrySet().stream()
                .filter(e -> e.getKey() != alvo).mapToLong(e -> e.getValue()).sum();
        Situacao inicio = new Situacao(true, alvo, (int) total, 0, 0, null, clock.instant(), null, usuario);
        Situacao antes = situacao.get();
        if (antes.emAndamento() || !situacao.compareAndSet(antes, inicio)) {
            throw new IllegalStateException("Já há uma migração em andamento");
        }
        Thread.ofVirtual().name("migracao-de-arquivos").start(() -> SISTEMA.executar(() -> {
            rodar(alvo);
            return null;
        }));
        return inicio;
    }

    /** Também usado direto pelos testes, sem thread. */
    void rodar(Destino alvo) {
        Set<String> comFalha = new HashSet<>();
        try {
            while (true) {
                List<RegistroDoArquivo> lote = arquivos.foraDe(alvo, comFalha, LOTE);
                if (lote.isEmpty()) {
                    break;
                }
                for (RegistroDoArquivo r : lote) {
                    try {
                        byte[] bytes = arquivos.lerConteudo(r);
                        String ref = arquivos.copiarConferindo(r, bytes, alvo);
                        arquivos.registrarMudanca(r, alvo, ref);
                        arquivos.apagarDaOrigem(r);
                        situacao.updateAndGet(s -> new Situacao(true, alvo, s.total(), s.movidos() + 1, s.falhas(),
                                s.ultimaFalha(), s.iniciadaEm(), null, s.iniciadaPor()));
                    } catch (RuntimeException e) {
                        comFalha.add(r.chave());
                        String motivo = r.caminhoLegivel() + ": " + e.getMessage();
                        LOG.warn("Migração de arquivos: {}", motivo);
                        situacao.updateAndGet(s -> new Situacao(true, alvo, s.total(), s.movidos(), s.falhas() + 1,
                                motivo, s.iniciadaEm(), null, s.iniciadaPor()));
                    }
                }
            }
        } catch (RuntimeException e) {
            LOG.error("Migração de arquivos interrompida", e);
            situacao.updateAndGet(s -> new Situacao(true, alvo, s.total(), s.movidos(), s.falhas() + 1,
                    "Migração interrompida: " + e.getMessage(), s.iniciadaEm(), null, s.iniciadaPor()));
        } finally {
            Situacao fim = situacao.updateAndGet(s -> new Situacao(false, alvo, s.total(), s.movidos(), s.falhas(),
                    s.ultimaFalha(), s.iniciadaEm(), clock.instant(), s.iniciadaPor()));
            LOG.info("Migração de arquivos para {} terminou: {} movido(s), {} falha(s)", alvo.nome(), fim.movidos(),
                    fim.falhas());
        }
    }
}
