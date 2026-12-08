package br.com.performacloud.platform.core.configuracoes.internal.dominio;

import java.util.Optional;

/** Porta de persistência das integrações. */
public interface IntegracaoRepositorio {

    Optional<Integracao> buscar(TipoIntegracao tipo);

    /** Lança {@code VersaoDesatualizadaException} se a versão não bater. */
    Integracao salvar(Integracao integracao);
}
