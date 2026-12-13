package br.com.performacloud.platform.core.telefonia.internal.dominio;

import java.util.List;
import java.util.Optional;

/** Porta de persistência dos ramais. */
public interface RamalRepositorio {

    List<Ramal> listar();

    Optional<Ramal> buscar(String usuarioId);

    /** Outro usuário já usa este número de ramal? */
    boolean numeroEmUso(String numero, String excetoUsuarioId);

    /** Grava e devolve com a versão nova. Lança {@code VersaoDesatualizadaException} se a versão não bater. */
    Ramal salvar(Ramal ramal, boolean novo);

    void remover(String usuarioId);
}
