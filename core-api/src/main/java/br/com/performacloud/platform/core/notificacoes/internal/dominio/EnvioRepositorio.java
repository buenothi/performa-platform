package br.com.performacloud.platform.core.notificacoes.internal.dominio;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EnvioRepositorio {

    /** Põe na fila. Se a mesma chave já foi para o mesmo destino, não duplica e devolve {@code false}. */
    boolean enfileirar(Envio envio);

    /** Ids dos pendentes cuja hora de tentar chegou, do mais antigo para o mais novo. */
    List<UUID> devidos(Instant agora, int limite);

    Optional<Envio> buscar(UUID id);

    void atualizar(Envio envio);

    /** @param status {@code null} traz todos */
    List<Envio> recentes(Envio.Status status, int limite);

    /** Limpeza: apaga o histórico mais antigo que {@code antes} (não apaga pendentes). */
    int apagarAntesDe(Instant antes);
}
