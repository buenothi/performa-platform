package br.com.performacloud.platform.core.notificacoes.internal.adaptadores.eventos;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import br.com.performacloud.platform.core.clientes.EstagioDaEmpresaAlterado;
import br.com.performacloud.platform.core.contratos.StatusDoContratoAlterado;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;
import br.com.performacloud.platform.core.vendas.LeadRecebido;
import br.com.performacloud.platform.core.notificacoes.internal.aplicacao.AlertasService;

/**
 * Ouve os eventos dos outros módulos depois do commit (registro de publicações do Spring Modulith, ADR-0008) e põe os
 * alertas na fila. Troca para o contexto "sistema" da Performa antes de abrir a transação: o evento pode vir de um
 * cliente (aceite pelo Smart Cloud), que não enxerga as tabelas de notificações. Por isso não usa
 * {@code @ApplicationModuleListener}, que abriria a transação ainda no contexto de quem publicou.
 * Uma falha aqui só vai para o log: a ação do usuário já foi gravada e não deve voltar erro por causa de um alerta.
 */
@Component
class GatilhosDeAlerta {

    private static final Logger LOG = LoggerFactory.getLogger(GatilhosDeAlerta.class);
    private static final TenantContext SISTEMA = new TenantContext(new UUID(0, 0), TipoTenant.OPERADOR, "sistema");

    private final AlertasService alertas;

    GatilhosDeAlerta(AlertasService alertas) {
        this.alertas = alertas;
    }

    @TransactionalEventListener
    void on(StatusDoContratoAlterado e) {
        comoSistema(() -> alertas.statusDoContrato(e.eventId(), e.empresaId(), e.contratoId(), e.numero(), e.de(), e.para(),
                e.atorTipo() == TipoTenant.CLIENTE));
    }

    @TransactionalEventListener
    void on(EstagioDaEmpresaAlterado e) {
        comoSistema(() -> alertas.estagioDaEmpresa(e.eventId(), e.empresaId(), e.para(), e.motivo()));
    }

    @TransactionalEventListener
    void on(LeadRecebido e) {
        comoSistema(() -> alertas.leadRecebido(e.eventId(), e.leadId(), e.nome(), e.empresa(), e.canal(), e.campanha(),
                e.responsavelNome(), e.repetido()));
    }

    private static void comoSistema(Runnable acao) {
        try {
            SISTEMA.executar(() -> {
                acao.run();
                return null;
            });
        } catch (RuntimeException ex) {
            LOG.error("Não foi possível pôr o alerta na fila", ex);
        }
    }
}
