package br.com.performacloud.platform.core.catalogo.internal.dominio;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência do catálogo. */
public interface ServicoRepositorio {

    List<Servico> listar(boolean soAtivos);

    Optional<Servico> buscar(UUID id);

    boolean codigoEmUso(String codigo, UUID exceto);

    /** Grava e devolve com a versão nova. Lança {@code VersaoDesatualizadaException} se a versão não bater. */
    Servico salvar(Servico servico, boolean novo);
}
