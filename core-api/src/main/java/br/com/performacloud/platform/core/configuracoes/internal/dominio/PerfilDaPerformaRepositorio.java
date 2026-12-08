package br.com.performacloud.platform.core.configuracoes.internal.dominio;

import java.util.Optional;

/** Porta de persistência do cadastro da Performa (uma linha só). */
public interface PerfilDaPerformaRepositorio {

    Optional<PerfilDaPerforma> buscar();

    /** Grava e devolve com a versão nova. Lança {@code VersaoDesatualizadaException} se a versão não bater. */
    PerfilDaPerforma salvar(PerfilDaPerforma perfil);
}
