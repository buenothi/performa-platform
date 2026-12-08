package br.com.performacloud.platform.core.clientes;

import java.util.UUID;

/**
 * Retrato da empresa exposto a outros módulos. Só tipos simples: quem lê não depende do domínio de Clientes.
 *
 * @param documento CNPJ ou CPF só com dígitos
 * @param sede      endereço da sede; {@code null} se ainda não foi cadastrado
 */
public record FichaDaEmpresa(UUID id, String tipoPessoa, String documento, String razaoSocial, String nomeFantasia,
                             String inscricaoEstadual, String inscricaoMunicipal, String estagio, Endereco sede) {

    public record Endereco(String cep, String logradouro, String numero, String complemento, String bairro,
                           String municipio, String uf) {

        /** Uma linha, como vai no texto do contrato. */
        public String completo() {
            StringBuilder sb = new StringBuilder(logradouro).append(", ").append(numero);
            if (complemento != null) {
                sb.append(", ").append(complemento);
            }
            if (bairro != null) {
                sb.append(", ").append(bairro);
            }
            sb.append(", ").append(municipio).append("/").append(uf);
            sb.append(", CEP ").append(cep, 0, 5).append('-').append(cep.substring(5));
            return sb.toString();
        }
    }
}
