package br.com.performacloud.platform.core.agenda.internal.dominio;

import java.util.List;
import java.util.Optional;

/** Porta de saída: agendas conectadas. Uma por pessoa e provedor. */
public interface ConexaoRepositorio {

    List<Conexao> daPessoa(String usuarioId);

    Optional<Conexao> buscar(String usuarioId, Provedor provedor);

    /** Grava; conectar de novo o mesmo provedor substitui a conexão anterior da pessoa. */
    void salvar(Conexao conexao);

    void remover(String usuarioId, Provedor provedor);
}
