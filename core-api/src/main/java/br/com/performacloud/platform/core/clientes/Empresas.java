package br.com.performacloud.platform.core.clientes;

import java.util.UUID;

/** O que outros módulos podem perguntar ao módulo Clientes. Respeita o Row Level Security do chamador. */
public interface Empresas {

    /** A empresa existe e é visível no tenant atual. */
    boolean existe(UUID empresaId);
}
