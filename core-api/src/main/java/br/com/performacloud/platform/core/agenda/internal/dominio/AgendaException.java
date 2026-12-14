package br.com.performacloud.platform.core.agenda.internal.dominio;

/** Falha esperada ao conectar ou consultar uma agenda, com uma mensagem que dá para mostrar à pessoa. */
public class AgendaException extends RuntimeException {

    public enum Motivo {
        /** O administrador ainda não ligou a integração do provedor em Configurações, ou falta a chave de segredos. */
        NAO_CONFIGURADA,
        /** O link de conexão venceu, já foi usado ou é de outra pessoa. */
        AUTORIZACAO_INVALIDA,
        /** A pessoa não está conectada a este provedor. */
        NAO_CONECTADA,
        /** O provedor recusou o token (acesso revogado, senha trocada): é preciso conectar de novo. */
        RECONECTAR,
        /** O provedor não respondeu ou respondeu algo inesperado. Tentar de novo pode resolver. */
        INDISPONIVEL
    }

    private final Motivo motivo;

    public AgendaException(Motivo motivo, String mensagem) {
        super(mensagem);
        this.motivo = motivo;
    }

    public AgendaException(Motivo motivo, String mensagem, Throwable causa) {
        super(mensagem, causa);
        this.motivo = motivo;
    }

    public Motivo motivo() {
        return motivo;
    }
}
