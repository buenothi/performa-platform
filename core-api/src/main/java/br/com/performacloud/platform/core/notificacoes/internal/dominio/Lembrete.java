package br.com.performacloud.platform.core.notificacoes.internal.dominio;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * "Me lembre disso em tal hora": texto livre, quando e por onde. Pode ser de uma empresa (aparece na ficha) ou solto.
 * Na hora marcada vira um {@link Envio}.
 */
public final class Lembrete {

    public enum Status { AGENDADO, DISPARADO, CANCELADO }

    private final UUID id;
    private final UUID empresaId;
    private final String texto;
    private final Instant quando;
    private final Destino destino;
    private Status status;
    private final String criadoPor;
    private final String criadoPorNome;
    private final Instant criadoEm;
    private Instant disparadoEm;

    public Lembrete(UUID id, UUID empresaId, String texto, Instant quando, Destino destino, Status status, String criadoPor,
                    String criadoPorNome, Instant criadoEm, Instant disparadoEm) {
        this.id = id;
        this.empresaId = empresaId;
        this.texto = texto;
        this.quando = quando;
        this.destino = destino;
        this.status = status;
        this.criadoPor = criadoPor;
        this.criadoPorNome = criadoPorNome;
        this.criadoEm = criadoEm;
        this.disparadoEm = disparadoEm;
    }

    public static Lembrete novo(UUID empresaId, String texto, Instant quando, Destino destino, String usuario,
                                String nomeDoUsuario, Instant agora) {
        String t = texto == null ? "" : texto.strip();
        if (t.isEmpty()) {
            throw new IllegalArgumentException("Escreva do que é o lembrete");
        }
        if (t.length() > 1000) {
            throw new IllegalArgumentException("O lembrete passa de 1000 caracteres");
        }
        if (quando == null || !quando.isAfter(agora.plusSeconds(30))) {
            throw new IllegalArgumentException("Escolha uma data e hora no futuro");
        }
        if (quando.isAfter(agora.plus(Duration.ofDays(366)))) {
            throw new IllegalArgumentException("O lembrete pode ser marcado para até um ano à frente");
        }
        if (destino == null) {
            throw new IllegalArgumentException("Escolha por onde receber o lembrete");
        }
        return new Lembrete(UUID.randomUUID(), empresaId, t, quando, destino, Status.AGENDADO, usuario,
                nomeDoUsuario, agora, null);
    }

    public void cancelar() {
        if (status != Status.AGENDADO) {
            throw new IllegalStateException("Este lembrete já foi " + (status == Status.DISPARADO ? "enviado" : "cancelado"));
        }
        status = Status.CANCELADO;
    }

    public void disparar(Instant agora) {
        if (status != Status.AGENDADO) {
            throw new IllegalStateException("Lembrete " + id + " não está agendado");
        }
        status = Status.DISPARADO;
        disparadoEm = agora;
    }

    public UUID id() { return id; }
    public UUID empresaId() { return empresaId; }
    public String texto() { return texto; }
    public Instant quando() { return quando; }
    public Destino destino() { return destino; }
    public Status status() { return status; }
    public String criadoPor() { return criadoPor; }
    public String criadoPorNome() { return criadoPorNome; }
    public Instant criadoEm() { return criadoEm; }
    public Instant disparadoEm() { return disparadoEm; }
}
