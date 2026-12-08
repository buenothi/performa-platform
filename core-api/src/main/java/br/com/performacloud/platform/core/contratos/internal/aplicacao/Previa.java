package br.com.performacloud.platform.core.contratos.internal.aplicacao;

import java.util.List;

/**
 * Pré-visualização: o documento como vai sair e o que ainda impede seguir.
 *
 * @param html       documento HTML completo e saneado
 * @param pendencias vazio quando dá para publicar o modelo ou enviar o contrato
 */
public record Previa(String html, List<String> pendencias) {
}
