package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Porta de saída dos contratos. O isolamento por tenant é do armazenamento (Row Level Security). */
public interface ContratoRepositorio {

    /**
     * Contratos visíveis, mais recentes primeiro.
     *
     * @param empresaId filtro opcional
     * @param status    filtro opcional
     */
    List<Contrato> listar(UUID empresaId, StatusContrato status, int limite);

    Optional<Contrato> buscar(UUID empresaId, UUID contratoId);

    /** Assinados cuja vigência começa até {@code hoje}. */
    List<Contrato> assinadosComVigenciaAte(LocalDate hoje);

    /** Próximo número no formato PC-2026-0001. */
    String proximoNumero(int ano);

    /**
     * Grava o contrato, o documento atual e a linha do tempo. Falha com {@code VersaoDesatualizadaException} se
     * alguém o alterou depois da leitura.
     */
    Contrato salvar(Contrato contrato);
}
