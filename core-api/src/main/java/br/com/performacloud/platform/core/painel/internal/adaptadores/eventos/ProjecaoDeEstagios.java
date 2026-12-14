package br.com.performacloud.platform.core.painel.internal.adaptadores.eventos;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import br.com.performacloud.platform.core.clientes.EmpresaCriada;
import br.com.performacloud.platform.core.clientes.EstagioDaEmpresaAlterado;
import br.com.performacloud.platform.core.painel.internal.dominio.HistoricoDeEstagios;
import br.com.performacloud.platform.core.painel.internal.dominio.MudancaDeEstagio;

/**
 * Mantém a projeção das mudanças de estágio. Roda depois do commit, com entrega garantida pelo outbox do Modulith;
 * o id do evento é a chave, então reentrega não duplica.
 */
@Component
class ProjecaoDeEstagios {

    private final HistoricoDeEstagios historico;

    ProjecaoDeEstagios(HistoricoDeEstagios historico) {
        this.historico = historico;
    }

    @ApplicationModuleListener
    void on(EmpresaCriada evento) {
        historico.registrar(evento.eventId(), new MudancaDeEstagio(evento.empresaId(), null, "LEAD", evento.ocorridoEm()));
    }

    @ApplicationModuleListener
    void on(EstagioDaEmpresaAlterado evento) {
        historico.registrar(evento.eventId(),
                new MudancaDeEstagio(evento.empresaId(), evento.de(), evento.para(), evento.ocorridoEm()));
    }
}
