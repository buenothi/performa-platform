package br.com.performacloud.platform.core.arquivos.internal.dominio;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Porta do índice de arquivos. */
public interface RegistroRepositorio {

    Optional<RegistroDoArquivo> buscar(String chave);

    void inserir(RegistroDoArquivo registro);

    void atualizar(RegistroDoArquivo registro);

    /** Quantos arquivos há em cada destino. */
    Map<Destino, Long> contarPorDestino();

    /** Até {@code limite} arquivos fora de {@code destino}, ignorando as chaves de {@code pular}. */
    List<RegistroDoArquivo> foraDe(Destino destino, Collection<String> pular, int limite);
}
