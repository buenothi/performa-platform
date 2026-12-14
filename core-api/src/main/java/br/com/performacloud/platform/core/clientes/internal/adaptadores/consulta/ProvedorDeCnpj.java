package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.ConsultaException;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCnpj;

/**
 * Um provedor público de dados da Receita por CNPJ. Recebe o CNPJ só com os 14 dígitos.
 * Lança {@link ConsultaException} com {@code naoEncontrado} quando o provedor diz que o CNPJ não existe,
 * e sem ele quando o provedor não respondeu (fora do ar, lento, limite de uso).
 */
interface ProvedorDeCnpj {

    String nome();

    DadosCnpj consultar(String cnpj);
}
