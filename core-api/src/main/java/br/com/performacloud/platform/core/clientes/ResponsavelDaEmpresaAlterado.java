package br.com.performacloud.platform.core.clientes;

import java.time.Instant;
import java.util.UUID;

/**
 * Mudou a pessoa do time Performa que cuida da empresa. {@code de} e {@code para} são ids de usuário do Auth Server
 * (null quando ninguém).
 */
public record ResponsavelDaEmpresaAlterado(UUID eventId, UUID empresaId, String ator, String de, String para,
                                           Instant ocorridoEm) {
}
