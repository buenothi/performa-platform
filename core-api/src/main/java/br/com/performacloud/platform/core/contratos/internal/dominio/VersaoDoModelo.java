package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Versão publicada de um modelo: imutável. Contratos apontam para a versão, então editar o modelo depois nunca muda
 * um contrato já gerado.
 *
 * @param referencias      variáveis que o corpo usa (catálogo, itens e manuais)
 * @param variaveisManuais nomes sem o prefixo {@code manual.}, preenchidos em cada contrato
 */
public record VersaoDoModelo(UUID id, UUID modeloId, int numero, String corpo, List<String> referencias,
                             List<String> variaveisManuais, Instant publicadaEm, String publicadaPor) {

    public VersaoDoModelo {
        referencias = List.copyOf(referencias);
        variaveisManuais = List.copyOf(variaveisManuais);
    }
}
