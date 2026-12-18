package br.com.performacloud.platform.core.financeiro.internal.aplicacao;

import java.math.BigDecimal;
import java.time.LocalDate;

import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca.FalhaNoGateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ConfiguracaoNfse;
import br.com.performacloud.platform.core.financeiro.internal.dominio.Gateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NotaFiscal.SituacaoDaNota;

/**
 * Porta do emissor de NFS-e. O Asaas emite na prefeitura cadastrada na conta (São Paulo: Nota Fiscal Paulistana) ou
 * no Emissor Nacional; outro emissor implementa a mesma porta. Falhas vêm como {@link FalhaNoGateway}.
 */
public interface EmissorDeNotas {

    Gateway tipo();

    boolean configurado();

    /**
     * Agenda a emissão. Com {@code cobrancaIdExterno} a nota fica ligada à cobrança no banco; sem ela, ao cliente.
     *
     * @return a situação logo depois de agendar (normalmente agendada, com o id do emissor)
     */
    SituacaoDaNota emitir(Pedido pedido, ConfiguracaoNfse config);

    SituacaoDaNota consultar(String idExterno);

    /** Pede o cancelamento (a prefeitura confirma depois; nem toda prefeitura aceita pela integração). */
    SituacaoDaNota cancelar(String idExterno);

    /**
     * O que vai na nota.
     *
     * @param referencia id da nota aqui (vai como referência externa)
     */
    record Pedido(String referencia, String cobrancaIdExterno, String clienteIdExterno, BigDecimal valor,
                  String descricao, LocalDate data) {
    }
}
