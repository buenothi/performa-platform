package br.com.performacloud.platform.core.notificacoes.internal.dominio;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Uma mensagem na fila, para um destino. A {@code chave} evita mandar o mesmo alerta duas vezes ao mesmo destino
 * (ex.: o id do evento, ou "empresa parada + empresa + data da última alteração"). Falha temporária volta para a fila
 * com espera crescente; depois de {@link #MAX_TENTATIVAS} ou numa falha definitiva, fica FALHOU até alguém reenviar.
 */
public final class Envio {

    public enum Status { PENDENTE, ENVIADO, FALHOU }

    public static final int MAX_TENTATIVAS = 5;
    private static final List<Duration> ESPERAS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(30), Duration.ofHours(2));

    private final UUID id;
    private final String chave;
    private final Destino destino;
    private final String origem;
    private final Mensagem mensagem;
    private Status status;
    private int tentativas;
    private Instant proximaTentativa;
    private String ultimoErro;
    private final Instant criadoEm;
    private Instant enviadoEm;

    public Envio(UUID id, String chave, Destino destino, String origem, Mensagem mensagem, Status status, int tentativas,
                 Instant proximaTentativa, String ultimoErro, Instant criadoEm, Instant enviadoEm) {
        this.id = id;
        this.chave = chave;
        this.destino = destino;
        this.origem = origem;
        this.mensagem = mensagem;
        this.status = status;
        this.tentativas = tentativas;
        this.proximaTentativa = proximaTentativa;
        this.ultimoErro = ultimoErro;
        this.criadoEm = criadoEm;
        this.enviadoEm = enviadoEm;
    }

    /** @param origem tipo de alerta ({@link TipoDeAlerta}), {@code LEMBRETE} ou {@code TESTE} */
    public static Envio novo(String chave, Destino destino, String origem, Mensagem mensagem, Instant agora) {
        if (chave == null || chave.isBlank() || chave.length() > 200) {
            throw new IllegalArgumentException("Chave do envio inválida");
        }
        return new Envio(UUID.randomUUID(), chave, destino, origem, mensagem, Status.PENDENTE, 0, agora, null, agora, null);
    }

    public void registrarSucesso(Instant agora) {
        exigirPendente();
        tentativas++;
        status = Status.ENVIADO;
        enviadoEm = agora;
        proximaTentativa = null;
        ultimoErro = null;
    }

    /** @param definitiva erro que não melhora tentando de novo (integração desligada, número inválido, 4xx) */
    public void registrarFalha(String erro, boolean definitiva, Instant agora) {
        exigirPendente();
        tentativas++;
        ultimoErro = erro == null ? "Erro desconhecido" : (erro.length() > 1000 ? erro.substring(0, 1000) : erro);
        if (definitiva || tentativas >= MAX_TENTATIVAS) {
            status = Status.FALHOU;
            proximaTentativa = null;
        } else {
            proximaTentativa = agora.plus(ESPERAS.get(Math.min(tentativas - 1, ESPERAS.size() - 1)));
        }
    }

    /** Alguém pediu para tentar de novo um envio que falhou: volta à fila com tentativas zeradas. */
    public void reenviar(Instant agora) {
        if (status != Status.FALHOU) {
            throw new IllegalStateException("Só dá para reenviar o que falhou");
        }
        status = Status.PENDENTE;
        tentativas = 0;
        proximaTentativa = agora;
    }

    private void exigirPendente() {
        if (status != Status.PENDENTE) {
            throw new IllegalStateException("Envio " + id + " não está pendente");
        }
    }

    public UUID id() { return id; }
    public String chave() { return chave; }
    public Destino destino() { return destino; }
    public String origem() { return origem; }
    public Mensagem mensagem() { return mensagem; }
    public Status status() { return status; }
    public int tentativas() { return tentativas; }
    public Instant proximaTentativa() { return proximaTentativa; }
    public String ultimoErro() { return ultimoErro; }
    public Instant criadoEm() { return criadoEm; }
    public Instant enviadoEm() { return enviadoEm; }
}
