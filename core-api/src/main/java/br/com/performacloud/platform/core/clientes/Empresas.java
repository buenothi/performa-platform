package br.com.performacloud.platform.core.clientes;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** O que outros módulos podem perguntar ao módulo Clientes. Respeita o Row Level Security do chamador. */
public interface Empresas {

    /** A empresa existe e é visível no tenant atual. */
    boolean existe(UUID empresaId);

    /** Dados cadastrais da empresa para quem precisa citá-la (por exemplo, o gerador de contratos). */
    Optional<FichaDaEmpresa> ficha(UUID empresaId);

    /** Razão social de cada empresa visível, para enriquecer listas. */
    Map<UUID, String> razoesSociais(Collection<UUID> empresaIds);

    /** Situação de cada empresa visível (no máximo {@code limite}), para o painel do time. */
    List<SituacaoDaEmpresa> situacoes(int limite);

    /** Um contrato da empresa entrou em vigor: a empresa passa a ATIVO (se ainda não estiver). */
    void marcarComoAtiva(UUID empresaId);
}
