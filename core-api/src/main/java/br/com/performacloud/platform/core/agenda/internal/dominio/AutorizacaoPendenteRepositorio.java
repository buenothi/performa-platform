package br.com.performacloud.platform.core.agenda.internal.dominio;

import java.time.Instant;
import java.util.Optional;

/** Porta de saída: autorizações em andamento. */
public interface AutorizacaoPendenteRepositorio {

    void guardar(AutorizacaoPendente autorizacao);

    /** Busca e apaga (uso único). */
    Optional<AutorizacaoPendente> consumir(String hashDoState);

    void apagarVencidas(Instant agora);
}
