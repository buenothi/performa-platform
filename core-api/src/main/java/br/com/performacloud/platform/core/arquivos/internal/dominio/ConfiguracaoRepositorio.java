package br.com.performacloud.platform.core.arquivos.internal.dominio;

import java.util.Optional;

public interface ConfiguracaoRepositorio {

    Optional<ConfiguracaoDoArmazenamento> buscar();

    /** Grava e devolve com a versão nova. */
    ConfiguracaoDoArmazenamento salvar(ConfiguracaoDoArmazenamento configuracao);
}
