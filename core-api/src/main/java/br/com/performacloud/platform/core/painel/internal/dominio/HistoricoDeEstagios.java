package br.com.performacloud.platform.core.painel.internal.dominio;

import java.util.List;
import java.util.UUID;

/** Porta da projeção das mudanças de estágio (tabela {@code painel.mudanca_de_estagio}). */
public interface HistoricoDeEstagios {

    /** Guarda uma entrada; o mesmo {@code id} de evento duas vezes não duplica. */
    void registrar(UUID id, MudancaDeEstagio mudanca);

    /** Todas as mudanças, em ordem de data. A base é pequena; acima de alguns milhares, filtrar por período. */
    List<MudancaDeEstagio> todas();
}
