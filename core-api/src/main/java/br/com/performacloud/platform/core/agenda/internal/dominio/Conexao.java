package br.com.performacloud.platform.core.agenda.internal.dominio;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * A agenda de um provedor conectada por uma pessoa do time. Os tokens chegam aqui já cifrados (o domínio não conhece a
 * chave): o refresh token dura meses e serve para pedir access tokens novos, que duram cerca de 1 hora.
 */
public final class Conexao {

    /** Margem para não usar um access token que vence no meio da chamada. */
    private static final Duration MARGEM = Duration.ofMinutes(2);

    public enum Situacao {
        ATIVA,
        /** O provedor recusou o refresh token (acesso revogado, senha trocada, app removido): conectar de novo. */
        RECONECTAR
    }

    private final UUID id;
    private final String usuarioId;
    private final Provedor provedor;
    private String conta;
    private String refreshTokenCifrado;
    private String accessTokenCifrado;
    private Instant accessTokenExpiraEm;
    private String escopos;
    private Situacao situacao;
    private final Instant conectadaEm;
    private Instant atualizadaEm;

    public Conexao(UUID id, String usuarioId, Provedor provedor, String conta, String refreshTokenCifrado,
                   String accessTokenCifrado, Instant accessTokenExpiraEm, String escopos, Situacao situacao,
                   Instant conectadaEm, Instant atualizadaEm) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.provedor = provedor;
        this.conta = conta;
        this.refreshTokenCifrado = refreshTokenCifrado;
        this.accessTokenCifrado = accessTokenCifrado;
        this.accessTokenExpiraEm = accessTokenExpiraEm;
        this.escopos = escopos;
        this.situacao = situacao;
        this.conectadaEm = conectadaEm;
        this.atualizadaEm = atualizadaEm;
    }

    /** Id novo para uma conexão: os tokens são cifrados com ele no contexto, então ele existe antes deles. */
    public static UUID novoId() {
        return UUID.randomUUID();
    }

    public static Conexao nova(UUID id, String usuarioId, Provedor provedor, String conta, String refreshTokenCifrado,
                               String accessTokenCifrado, Instant accessTokenExpiraEm, String escopos, Instant agora) {
        if (refreshTokenCifrado == null) {
            throw new AgendaException(AgendaException.Motivo.INDISPONIVEL,
                    provedor.nome() + " não devolveu acesso permanente. Tente conectar de novo.");
        }
        return new Conexao(id, usuarioId, provedor, conta, refreshTokenCifrado, accessTokenCifrado, accessTokenExpiraEm,
                escopos, Situacao.ATIVA, agora, agora);
    }

    public boolean accessTokenValido(Instant agora) {
        return situacao == Situacao.ATIVA && accessTokenCifrado != null && accessTokenExpiraEm != null
                && agora.plus(MARGEM).isBefore(accessTokenExpiraEm);
    }

    /**
     * Guarda o access token renovado. A Microsoft troca o refresh token a cada renovação; o Google, não
     * ({@code refreshNovoCifrado} nulo mantém o atual).
     */
    public void renovada(String accessCifrado, Instant expiraEm, String refreshNovoCifrado, Instant agora) {
        this.accessTokenCifrado = accessCifrado;
        this.accessTokenExpiraEm = expiraEm;
        if (refreshNovoCifrado != null) {
            this.refreshTokenCifrado = refreshNovoCifrado;
        }
        this.situacao = Situacao.ATIVA;
        this.atualizadaEm = agora;
    }

    public void precisaReconectar(Instant agora) {
        this.situacao = Situacao.RECONECTAR;
        this.accessTokenCifrado = null;
        this.accessTokenExpiraEm = null;
        this.atualizadaEm = agora;
    }

    /** Contexto do cofre para cada token: amarra o texto cifrado a esta conexão. */
    public static String contexto(UUID id, String token) {
        return "AGENDA." + id + "." + token;
    }

    public UUID id() { return id; }
    public String usuarioId() { return usuarioId; }
    public Provedor provedor() { return provedor; }
    public String conta() { return conta; }
    public String refreshTokenCifrado() { return refreshTokenCifrado; }
    public String accessTokenCifrado() { return accessTokenCifrado; }
    public Instant accessTokenExpiraEm() { return accessTokenExpiraEm; }
    public String escopos() { return escopos; }
    public Situacao situacao() { return situacao; }
    public Instant conectadaEm() { return conectadaEm; }
    public Instant atualizadaEm() { return atualizadaEm; }
}
