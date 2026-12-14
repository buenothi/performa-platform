package br.com.performacloud.platform.core.notificacoes.internal.aplicacao;

import br.com.performacloud.platform.core.notificacoes.internal.dominio.Destino;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Mensagem;

/** Porta de saída: entrega uma mensagem num canal. Os adaptadores falam com Slack, Teams, Meta e Evolution. */
public interface Mensageiro {

    /** @throws FalhaNoEnvio se o canal recusou ou não respondeu */
    void enviar(Destino destino, Mensagem mensagem);

    class FalhaNoEnvio extends RuntimeException {

        private final boolean definitiva;

        /** @param definitiva tentar de novo não adianta (integração desligada, credencial ou número recusado) */
        public FalhaNoEnvio(String mensagem, boolean definitiva) {
            super(mensagem);
            this.definitiva = definitiva;
        }

        public boolean definitiva() {
            return definitiva;
        }
    }
}
