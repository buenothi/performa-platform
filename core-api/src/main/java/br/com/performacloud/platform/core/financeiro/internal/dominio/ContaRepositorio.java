package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência do plano de contas. */
public interface ContaRepositorio {

    List<Conta> listar();

    Optional<Conta> buscar(UUID id);

    Optional<Conta> porPapel(PapelDaConta papel);

    boolean existeCodigo(String codigo);

    /** Lança {@code VersaoDesatualizadaException} se a versão não bater. */
    Conta salvar(Conta conta, boolean nova);

    void excluir(UUID id);
}
