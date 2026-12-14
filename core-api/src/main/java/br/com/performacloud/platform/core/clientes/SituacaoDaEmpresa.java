package br.com.performacloud.platform.core.clientes;

import java.time.Instant;
import java.util.UUID;

/**
 * O mínimo da empresa para o painel do time: onde está no ciclo, o que falta no cadastro e quando mexeram nela.
 *
 * @param sedeConfirmada a sede tem código IBGE (o CEP foi confirmado pela busca)
 * @param responsavelId pessoa do time que cuida da empresa (id do usuário no Auth Server), ou null
 */
public record SituacaoDaEmpresa(UUID id, String razaoSocial, String nomeFantasia, String estagio, Integer qtdUsuarios,
                                boolean sedeConfirmada, String responsavelId, Instant criadoEm, Instant atualizadoEm) {
}
