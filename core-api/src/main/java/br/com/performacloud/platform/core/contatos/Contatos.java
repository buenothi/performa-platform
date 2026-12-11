package br.com.performacloud.platform.core.contatos;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** O que outros módulos podem perguntar ao módulo Contatos. Respeita o Row Level Security do chamador. */
public interface Contatos {

    /** Contatos ativos da empresa, em ordem de nome. */
    List<ResumoDoContato> daEmpresa(UUID empresaId);

    /** Papéis presentes entre os contatos ativos de cada empresa visível (empresas sem contato ficam de fora). */
    Map<UUID, Set<String>> papeisPorEmpresa();
}
