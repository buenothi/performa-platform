package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Porta de saída dos modelos. Só o time Performa enxerga modelos (Row Level Security). */
public interface ModeloRepositorio {

    /** Modelos em ordem de nome. */
    List<Modelo> listar();

    Optional<Modelo> buscar(UUID id);

    Optional<VersaoDoModelo> buscarVersao(UUID versaoId);

    /**
     * Grava o modelo e as versões novas. Falha com {@code VersaoDesatualizadaException} se alguém o alterou depois
     * da leitura.
     */
    Modelo salvar(Modelo modelo);
}
