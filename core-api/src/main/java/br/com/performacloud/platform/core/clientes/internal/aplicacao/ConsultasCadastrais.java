package br.com.performacloud.platform.core.clientes.internal.aplicacao;

import br.com.performacloud.platform.core.clientes.internal.dominio.Porte;

/**
 * Porta de saída: consultas públicas para pré-preencher o cadastro (dados da Receita por CNPJ e endereço por CEP).
 * O provedor fica no adaptador; trocar de provedor não muda nada aqui.
 */
public interface ConsultasCadastrais {

    DadosCnpj consultarCnpj(String cnpj);

    DadosCep consultarCep(String cep);

    record DadosCnpj(String cnpj, String razaoSocial, String nomeFantasia, Porte porte, String situacaoCadastral,
                     DadosCep endereco) {
    }

    record DadosCep(String cep, String logradouro, String numero, String complemento, String bairro,
                    String municipio, String codigoIbge, String uf) {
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
