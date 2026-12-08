package br.com.performacloud.platform.core.contratos.internal.dominio;

/**
 * Uma variável que o modelo pode usar.
 *
 * @param nome        caminho como vai no modelo, por exemplo {@code empresa.razao_social}
 * @param grupo       para organizar o editor (Empresa, Signatário, Contrato, Itens, Performa)
 * @param obrigatoria sem valor, o contrato não pode ser enviado
 * @param exemplo     valor usado na pré-visualização do modelo
 */
public record Variavel(String nome, String descricao, String grupo, boolean obrigatoria, Object exemplo) {
}
