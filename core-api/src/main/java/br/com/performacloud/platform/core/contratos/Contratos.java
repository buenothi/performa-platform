package br.com.performacloud.platform.core.contratos;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** O que outros módulos podem perguntar ao módulo Contratos. Respeita o Row Level Security do chamador. */
public interface Contratos {

    /**
     * Status dos contratos ainda em andamento (RASCUNHO, AGUARDANDO_ASSINATURA, ASSINADO) de cada empresa visível.
     * Empresas sem contrato em andamento ficam de fora.
     */
    Map<UUID, Set<String>> emAndamentoPorEmpresa();
}
