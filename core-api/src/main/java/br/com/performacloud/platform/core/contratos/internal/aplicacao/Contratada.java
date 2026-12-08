package br.com.performacloud.platform.core.contratos.internal.aplicacao;

/**
 * A Performa como parte do contrato ({@code performa.*} nos modelos). Vem do módulo Configurações.
 *
 * @param documento CNPJ só com dígitos
 */
public record Contratada(String razaoSocial, String documento, String endereco) {
}
