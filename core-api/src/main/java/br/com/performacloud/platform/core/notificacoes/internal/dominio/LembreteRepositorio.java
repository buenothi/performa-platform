package br.com.performacloud.platform.core.notificacoes.internal.dominio;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LembreteRepositorio {

    void inserir(Lembrete lembrete);

    void atualizar(Lembrete lembrete);

    Optional<Lembrete> buscar(UUID id);

    /** @param empresaId {@code null} traz os de todas as empresas e os soltos */
    List<Lembrete> listar(UUID empresaId, boolean soAgendados, int limite);

    /** Agendados cuja hora chegou. */
    List<Lembrete> vencidos(Instant agora, int limite);
}
