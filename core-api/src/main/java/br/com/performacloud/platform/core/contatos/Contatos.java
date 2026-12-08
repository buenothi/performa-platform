package br.com.performacloud.platform.core.contatos;

import java.util.List;
import java.util.UUID;

/** O que outros módulos podem perguntar ao módulo Contatos. Respeita o Row Level Security do chamador. */
public interface Contatos {

    /** Contatos ativos da empresa, em ordem de nome. */
    List<ResumoDoContato> daEmpresa(UUID empresaId);
}
