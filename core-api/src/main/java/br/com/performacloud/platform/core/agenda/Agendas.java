package br.com.performacloud.platform.core.agenda;

import java.time.Instant;
import java.util.List;

/** Agendas conectadas pelas pessoas do time, para outros módulos (ex.: o funil de vendas). */
public interface Agendas {

    /**
     * Eventos de todas as agendas que a pessoa conectou, em ordem de início. Uma agenda que falhar fica de fora
     * (a tela de Agenda é quem mostra o aviso); se nenhuma estiver conectada, a lista vem vazia.
     */
    List<EventoDeAgenda> eventos(String usuarioId, Instant de, Instant ate);
}
