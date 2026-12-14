package br.com.performacloud.platform.core.arquivos.internal.aplicacao;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;
import br.com.performacloud.platform.core.configuracoes.Integracoes;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * Credenciais do destino, vindas de Configurações &gt; Integrações. As integrações só são visíveis ao time Performa
 * (RLS), mas um cliente também abre PDFs: por isso a leitura roda numa transação própria, como sistema.
 */
@Component
class CredenciaisDosDestinos {

    private static final TenantContext SISTEMA = new TenantContext(new UUID(0, 0), TipoTenant.OPERADOR, "sistema");

    private final Integracoes integracoes;
    private final TransactionTemplate novaTransacao;

    CredenciaisDosDestinos(Integracoes integracoes, PlatformTransactionManager transacoes) {
        this.integracoes = integracoes;
        this.novaTransacao = new TransactionTemplate(transacoes);
        this.novaTransacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.novaTransacao.setReadOnly(true);
    }

    /** Vazio se o destino depende de uma integração desligada ou não configurada. */
    Optional<Map<String, String>> de(Destino destino) {
        if (destino.integracao().isEmpty()) {
            return Optional.of(Map.of());
        }
        String tipo = destino.integracao().get();
        return SISTEMA.executar(() -> novaTransacao.execute(s -> integracoes.ativa(tipo)))
                .map(Integracoes.Credenciais::valores);
    }
}
