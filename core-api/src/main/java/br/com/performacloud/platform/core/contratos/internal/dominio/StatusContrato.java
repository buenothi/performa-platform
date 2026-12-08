package br.com.performacloud.platform.core.contratos.internal.dominio;

/**
 * Estados do contrato nesta entrega. Em revisão, suspenso, em encerramento e encerrado (desenho do projeto) chegam
 * com as regras que os disparam.
 */
public enum StatusContrato {
    /** Comercial monta itens, condições e variáveis. Única fase editável. */
    RASCUNHO,
    /** Documento gerado e congelado (hash); o cliente pode ler e aceitar. */
    AGUARDANDO_ASSINATURA,
    /** Cliente aceitou o documento; falta começar a vigência. */
    ASSINADO,
    /** Em vigor: publicou ContratoAtivado. */
    ATIVO,
    /** Desistência ou recusa antes da assinatura. Nada é faturado. */
    CANCELADO
}
