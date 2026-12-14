package br.com.performacloud.platform.core.clientes.internal.aplicacao;

import br.com.performacloud.platform.core.clientes.internal.dominio.Porte;

/**
 * Porta de saída: consultas públicas para pré-preencher o cadastro (dados da Receita por CNPJ e endereço por CEP).
 * Os provedores ficam no adaptador (com alternativas quando um cai); trocar de provedor não muda nada aqui.
 */
public interface ConsultasCadastrais {

    DadosCnpj consultarCnpj(String cnpj);

    DadosCep consultarCep(String cep);

    /** {@code fonte}: o provedor que respondeu (ex.: BrasilAPI), para o time saber de onde veio o dado. */
    record DadosCnpj(String cnpj, String razaoSocial, String nomeFantasia, Porte porte, String situacaoCadastral,
                     DadosCep endereco, String fonte) {

        public DadosCnpj comEndereco(DadosCep outro) {
            return new DadosCnpj(cnpj, razaoSocial, nomeFantasia, porte, situacaoCadastral, outro, fonte);
        }
    }

    record DadosCep(String cep, String logradouro, String numero, String complemento, String bairro,
                    String municipio, String codigoIbge, String uf) {

        public DadosCep comCodigoIbge(String codigo) {
            return new DadosCep(cep, logradouro, numero, complemento, bairro, municipio, codigo, uf);
        }
    }

    /** A consulta não deu resultado. {@code naoEncontrado} distingue "não existe" de "o provedor não respondeu". */
    class ConsultaException extends RuntimeException {

        private final boolean naoEncontrado;

        public ConsultaException(boolean naoEncontrado, String mensagem) {
            super(mensagem);
            this.naoEncontrado = naoEncontrado;
        }

        public boolean naoEncontrado() {
            return naoEncontrado;
        }
    }
}
