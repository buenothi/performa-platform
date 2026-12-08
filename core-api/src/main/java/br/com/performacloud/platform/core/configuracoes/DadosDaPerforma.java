package br.com.performacloud.platform.core.configuracoes;

/**
 * A Performa como empresa: é quem aparece como contratada nos contratos ({@code performa.*} nos modelos).
 *
 * @param cnpj só dígitos; pode faltar enquanto ninguém preencheu
 */
public record DadosDaPerforma(String razaoSocial, String nomeFantasia, String cnpj, String endereco, String email,
                              String telefone, String site) {
}
