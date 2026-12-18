package br.com.performacloud.platform.core.financeiro.internal.aplicacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import br.com.performacloud.platform.core.financeiro.internal.dominio.Cobranca;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoFinanceira;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.StatusDaCobranca;

/** Porta do banco de cobrança (Asaas hoje; outro banco amanhã implementa a mesma porta). */
public interface GatewayDeCobranca {

    Gateway tipo();

    /** Integração ligada e com chave em Configurações &gt; Integrações. */
    boolean configurado();

    /** Cadastra o pagador e devolve o id dele no banco. */
    String cadastrarCliente(Pagador pagador);

    Emitida emitir(String clienteId, Cobranca cobranca, ConfiguracaoFinanceira config);

    Situacao consultar(String idExterno);

    void cancelar(String idExterno);

    /** Confere o token que o banco manda no webhook (comparação em tempo constante). */
    boolean webhookAutentico(String token);

    record Pagador(UUID empresaId, String nome, String documento, String email, String cep, String numero) {
    }

    record Emitida(String idExterno, String link) {
    }

    /**
     * @param valorPago    o que o cliente pagou (com juros e multa, se houve)
     * @param valorLiquido o que sobrou depois da tarifa do banco
     */
    record Situacao(StatusDaCobranca status, LocalDate pagoEm, BigDecimal valorPago, BigDecimal valorLiquido) {
    }

    /** O banco recusou ou não respondeu. A mensagem é mostrada ao time. */
    class FalhaNoGateway extends RuntimeException {

        public FalhaNoGateway(String mensagem) {
            super(mensagem);
        }

        public FalhaNoGateway(String mensagem, Throwable causa) {
            super(mensagem, causa);
        }
    }
}
