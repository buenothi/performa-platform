package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Porta dos exercícios encerrados e da data de fechamento do período. */
public interface ExercicioRepositorio {

    List<Exercicio> listar();

    Optional<Exercicio> buscar(int ano);

    void salvar(Exercicio exercicio);

    /** Nenhum lançamento com data até aqui (nulo = tudo aberto). */
    Optional<LocalDate> bloqueadoAte();

    void bloquearAte(LocalDate data);

    /** Ano do lançamento mais antigo (vazio se o livro está vazio). */
    Optional<Integer> primeiroAnoComLancamento();
}
