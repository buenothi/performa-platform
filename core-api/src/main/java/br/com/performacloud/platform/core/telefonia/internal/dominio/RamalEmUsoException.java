package br.com.performacloud.platform.core.telefonia.internal.dominio;

/** Dois usuários não podem ter o mesmo ramal: a central derrubaria o registro de um deles. */
public class RamalEmUsoException extends RuntimeException {

    public RamalEmUsoException(String numero) {
        super("O ramal " + numero + " já é de outra pessoa do time");
    }
}
