package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.time.Instant;

/**
 * Linha do tempo do contrato.
 *
 * @param de       {@code null} na criação
 * @param atorTipo OPERADOR (time Performa), CLIENTE ou SISTEMA
 */
public record MudancaDeStatus(StatusContrato de, StatusContrato para, String motivo, String ator, String atorTipo,
                              Instant em) {
}
