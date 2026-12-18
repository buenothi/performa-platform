package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência das despesas (contas a pagar). */
public interface DespesaRepositorio {

    Despesa salvar(Despesa despesa, boolean nova);

    Optional<Despesa> buscar(UUID id);

    /** Filtros nulos não filtram; {@code de} e {@code ate} são do vencimento. */
    record Filtro(StatusDaDespesa status, LocalDate de, LocalDate ate, int limite) {
    }

    List<Despesa> listar(Filtro filtro);
}
