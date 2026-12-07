package br.com.performacloud.platform.core.shared;

import java.util.UUID;

/**
 * Concorrência otimista: o recurso mudou depois que o chamador o leu (o {@code If-Match} não bate).
 * Exceção de domínio, sem dependência de JPA; os adaptadores de persistência traduzem para ela.
 */
public class VersaoDesatualizadaException extends RuntimeException {

    public VersaoDesatualizadaException(String recurso, UUID id) {
        super(recurso + " " + id + " foi alterado por outra pessoa");
    }
}
