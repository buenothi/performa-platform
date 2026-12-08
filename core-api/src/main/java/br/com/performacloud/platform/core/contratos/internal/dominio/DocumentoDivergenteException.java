package br.com.performacloud.platform.core.contratos.internal.dominio;

/** O cliente aceitou um documento diferente do atual (foi regerado enquanto ele lia). */
public class DocumentoDivergenteException extends RuntimeException {

    public DocumentoDivergenteException() {
        super("O documento mudou depois que você o abriu. Abra de novo e confira antes de aceitar.");
    }
}
