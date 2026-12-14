package br.com.performacloud.platform.core.notificacoes.internal.dominio;

import java.util.Optional;

public interface RegraRepositorio {

    Optional<RegraDeAlerta> buscar(TipoDeAlerta tipo);

    /** Grava conferindo a versão (trava otimista); devolve a regra com a versão nova. */
    RegraDeAlerta salvar(RegraDeAlerta regra);
}
