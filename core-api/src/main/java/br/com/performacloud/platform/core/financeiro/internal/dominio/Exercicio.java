package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Exercício social (ano civil) encerrado: o resultado foi apurado (receitas e despesas zeradas contra lucros ou
 * prejuízos acumulados) e o período ficou fechado. Reaberto, o encerramento é estornado.
 */
public record Exercicio(int ano, Status status, BigDecimal resultado, UUID lancamentoId, Instant encerradoEm,
                        String encerradoPor, Instant reabertoEm, String reabertoPor, String motivoReabertura) {

    public enum Status { ENCERRADO, REABERTO }

    public LocalDate inicio() {
        return LocalDate.of(ano, 1, 1);
    }

    public LocalDate fim() {
        return LocalDate.of(ano, 12, 31);
    }

    public boolean encerrado() {
        return status == Status.ENCERRADO;
    }
}
