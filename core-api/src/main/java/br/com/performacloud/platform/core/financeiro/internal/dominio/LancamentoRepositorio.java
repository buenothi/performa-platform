package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência do livro de lançamentos (só inclui; o único ajuste é marcar o estorno). */
public interface LancamentoRepositorio {

    /** Grava e devolve com o número sequencial. */
    Lancamento salvar(Lancamento lancamento);

    Optional<Lancamento> buscar(UUID id);

    void marcarEstornado(UUID id, UUID estornoId);

    /** Filtros nulos não filtram. {@code busca} procura no histórico e no documento. */
    record Filtro(LocalDate de, LocalDate ate, UUID contaId, OrigemDoLancamento origem, String busca, int limite) {
    }

    /** Do mais recente para o mais antigo. */
    List<Lancamento> listar(Filtro filtro);

    /** Lançamentos (com todas as partidas) que tocam alguma das contas no intervalo, em ordem de data e número. */
    List<Lancamento> queTocam(Collection<UUID> contaIds, LocalDate de, LocalDate ate);

    /** Débitos e créditos por conta analítica, com data no intervalo (limites nulos = sem limite). */
    Map<UUID, Movimento> movimentos(LocalDate de, LocalDate ate);

    /**
     * Como {@link #movimentos}, sem o encerramento do exercício (nem o estorno dele): é o que a DRE e o resultado do
     * mês mostram, já que o encerramento zera as contas de resultado.
     */
    Map<UUID, Movimento> movimentosSemEncerramento(LocalDate de, LocalDate ate);

    boolean contaTemPartidas(UUID contaId);
}
