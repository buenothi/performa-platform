package br.com.performacloud.platform.core.agenda.internal.dominio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Um "Conectar agenda" em andamento: a pessoa foi ao Google ou à Microsoft e ainda não voltou. Guarda o {@code state}
 * (só o hash) e o verificador PKCE. Vale 10 minutos e é de uso único: na volta, só serve para a mesma pessoa e o mesmo
 * provedor, o que impede alguém de ligar a própria conta na sessão de outra pessoa.
 */
public record AutorizacaoPendente(String hashDoState, String usuarioId, Provedor provedor, String verificador,
                                  Instant expiraEm) {

    public static final Duration VALIDADE = Duration.ofMinutes(10);
    private static final SecureRandom ALEATORIO = new SecureRandom();

    /** A autorização e o {@code state} em claro, que só vai na URL para o provedor. */
    public record Nova(AutorizacaoPendente autorizacao, String state) {

        /** {@code code_challenge} do PKCE (S256). */
        public String desafio() {
            return base64Url(sha256(autorizacao.verificador()));
        }
    }

    public static Nova nova(String usuarioId, Provedor provedor, Instant agora) {
        String state = aleatorio(32);
        String verificador = aleatorio(48);
        return new Nova(new AutorizacaoPendente(hash(state), usuarioId, provedor, verificador, agora.plus(VALIDADE)), state);
    }

    /** Confere a volta do provedor. Lança {@link AgendaException} com {@code AUTORIZACAO_INVALIDA} se não servir. */
    public void conferir(String usuarioId, Provedor provedor, Instant agora) {
        if (!this.usuarioId.equals(usuarioId) || this.provedor != provedor) {
            throw new AgendaException(AgendaException.Motivo.AUTORIZACAO_INVALIDA,
                    "Este link de conexão não é seu. Comece de novo em Agenda.");
        }
        if (!agora.isBefore(expiraEm)) {
            throw new AgendaException(AgendaException.Motivo.AUTORIZACAO_INVALIDA,
                    "A conexão demorou mais de 10 minutos. Comece de novo em Agenda.");
        }
    }

    public static String hash(String state) {
        return HexFormat.of().formatHex(sha256(state));
    }

    private static String aleatorio(int bytes) {
        byte[] b = new byte[bytes];
        ALEATORIO.nextBytes(b);
        return base64Url(b);
    }

    private static String base64Url(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static byte[] sha256(String texto) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
