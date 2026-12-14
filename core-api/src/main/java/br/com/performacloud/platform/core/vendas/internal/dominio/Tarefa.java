package br.com.performacloud.platform.core.vendas.internal.dominio;

import java.time.Instant;
import java.util.UUID;

/** Tarefa de prospecção ou follow-up de um lead: o que fazer, até quando e por quem. */
public final class Tarefa {

    private final UUID id;
    private final UUID leadId;
    private TipoDeTarefa tipo;
    private String titulo;
    private Instant venceEm;
    private Pessoa responsavel;
    private Instant concluidaEm;
    private String concluidaPor;
    private final Instant criadoEm;
    private final String criadoPor;
    private final long versao;

    public record Dados(TipoDeTarefa tipo, String titulo, Instant venceEm, Pessoa responsavel) {
    }

    public Tarefa(UUID id, UUID leadId, Dados dados, Instant concluidaEm, String concluidaPor, Instant criadoEm,
                  String criadoPor, long versao) {
        this.id = id;
        this.leadId = leadId;
        this.concluidaEm = concluidaEm;
        this.concluidaPor = concluidaPor;
        this.criadoEm = criadoEm;
        this.criadoPor = criadoPor;
        this.versao = versao;
        aplicar(dados);
    }

    public static Tarefa nova(UUID id, UUID leadId, Dados dados, String usuario, Instant agora) {
        return new Tarefa(id, leadId, dados, null, null, agora, usuario, 0);
    }

    public void atualizar(Dados dados) {
        if (concluida()) {
            throw new IllegalStateException("Tarefa concluída não muda; reabra antes");
        }
        aplicar(dados);
    }

    private void aplicar(Dados d) {
        if (d.tipo() == null) {
            throw new IllegalArgumentException("Informe o tipo da tarefa");
        }
        if (d.venceEm() == null) {
            throw new IllegalArgumentException("Informe o prazo da tarefa");
        }
        this.tipo = d.tipo();
        this.titulo = Campos.texto(d.titulo(), "o que fazer", 200, true);
        this.venceEm = d.venceEm();
        this.responsavel = d.responsavel();
    }

    public void concluir(String usuario, Instant agora) {
        if (concluida()) {
            throw new IllegalStateException("Esta tarefa já foi concluída");
        }
        this.concluidaEm = agora;
        this.concluidaPor = usuario;
    }

    public void reabrir() {
        this.concluidaEm = null;
        this.concluidaPor = null;
    }

    public boolean concluida() {
        return concluidaEm != null;
    }

    public boolean atrasada(Instant agora) {
        return !concluida() && venceEm.isBefore(agora);
    }

    public UUID id() { return id; }
    public UUID leadId() { return leadId; }
    public TipoDeTarefa tipo() { return tipo; }
    public String titulo() { return titulo; }
    public Instant venceEm() { return venceEm; }
    public Pessoa responsavel() { return responsavel; }
    public Instant concluidaEm() { return concluidaEm; }
    public String concluidaPor() { return concluidaPor; }
    public Instant criadoEm() { return criadoEm; }
    public String criadoPor() { return criadoPor; }
    public long versao() { return versao; }
}
