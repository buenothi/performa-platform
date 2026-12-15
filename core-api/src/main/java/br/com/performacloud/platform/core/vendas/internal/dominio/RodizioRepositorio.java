package br.com.performacloud.platform.core.vendas.internal.dominio;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Porta de persistência do rodízio: quem do time recebe os leads capturados. */
public interface RodizioRepositorio {

    /** Pessoa no rodízio e quando recebeu o último lead (nulo se ainda não recebeu). */
    record Participante(Pessoa pessoa, Instant ultimoLeadEm) {
    }

    /** Na ordem da lista que o time montou. */
    List<Participante> participantes();

    /** Troca a lista inteira. Quem continua mantém a data do último lead, para a vez não voltar ao começo. */
    void substituir(List<Pessoa> pessoas);

    /**
     * Escolhe quem recebe o próximo lead (quem recebeu há mais tempo, ou nunca recebeu) e marca {@code agora} como
     * o último lead dessa pessoa. Trava a linha, para dois leads simultâneos não caírem com a mesma pessoa.
     * Vazio quando ninguém está no rodízio.
     */
    Optional<Pessoa> proximaDaVez(Instant agora);
}
