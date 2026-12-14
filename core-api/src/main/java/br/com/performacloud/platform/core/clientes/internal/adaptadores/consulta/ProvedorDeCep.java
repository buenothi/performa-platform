package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.ConsultaException;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCep;

/** Um provedor público de endereço por CEP (8 dígitos). Erros como em {@link ProvedorDeCnpj}. */
interface ProvedorDeCep {

    String nome();

    DadosCep consultar(String cep);
}
