package br.com.performacloud.platform.core.vendas.internal.dominio;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Lead do funil: uma pessoa (e, quando houver, a empresa dela) que ainda não é cliente. Anda pelos estágios até
 * Ganho ou Perdido; o ganho pode virar empresa ({@link #converter}). Não se apaga: o perdido fica para relatório.
 */
public final class Lead {

    private final UUID id;
    private String nome;
    private String empresa;
    private String documento;
    private String cargo;
    private String email;
    private String telefone;
    private String whatsapp;
    private Canal canal;
    private String campanha;
    private final String idExterno;
    private final Origem origem;
    private BigDecimal valorEstimado;
    private String observacoes;
    private EstagioDoLead estagio;
    private Instant estagioDesde;
    private String motivoPerda;
    private Pessoa responsavel;
    private UUID empresaId;
    private final Instant criadoEm;
    private final String criadoPor;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    /** O que a pessoa edita no formulário do lead. Estágio, responsável e conversão têm ações próprias. */
    public record Dados(String nome, String empresa, String documento, String cargo, String email, String telefone,
                        String whatsapp, Canal canal, String campanha, BigDecimal valorEstimado, String observacoes) {
    }

    /** Estado completo, para o adaptador de persistência reconstruir o lead. */
    public record Estado(UUID id, Dados dados, String idExterno, Origem origem, EstagioDoLead estagio, Instant estagioDesde,
                         String motivoPerda, Pessoa responsavel, UUID empresaId, Instant criadoEm, String criadoPor,
                         Instant atualizadoEm, String atualizadoPor, long versao) {
    }

    public Lead(Estado e) {
        this.id = e.id();
        this.idExterno = e.idExterno();
        this.origem = e.origem();
        this.criadoEm = e.criadoEm();
        this.criadoPor = e.criadoPor();
        this.versao = e.versao();
        aplicar(e.dados());
        this.estagio = e.estagio();
        this.estagioDesde = e.estagioDesde();
        this.motivoPerda = e.motivoPerda();
        this.responsavel = e.responsavel();
        this.empresaId = e.empresaId();
        this.atualizadoEm = e.atualizadoEm();
        this.atualizadoPor = e.atualizadoPor();
    }

    /** Lead novo, no estágio Novo. Sem responsável informado, fica com quem cadastrou. */
    public static Lead novo(UUID id, Dados dados, String idExterno, Pessoa responsavel, String usuario, Instant agora) {
        return novo(id, dados, idExterno, null, responsavel, usuario, agora);
    }

    /** Lead novo com a origem (UTM) de onde veio: captura pela página pública ou por anúncio. */
    public static Lead novo(UUID id, Dados dados, String idExterno, Origem origem, Pessoa responsavel, String usuario,
                            Instant agora) {
        String externo = idExterno == null || idExterno.isBlank() ? null : idExterno.strip();
        if (externo != null && externo.length() > 100) {
            throw new IllegalArgumentException("Id externo passa de 100 caracteres");
        }
        return new Lead(new Estado(id, dados, externo, origem, EstagioDoLead.NOVO, agora, null, responsavel, null, agora,
                usuario, agora, usuario, 0));
    }

    public void atualizar(Dados dados, String usuario, Instant agora) {
        aplicar(dados);
        tocar(usuario, agora);
    }

    private void aplicar(Dados d) {
        this.nome = Campos.texto(d.nome(), "o nome do lead", 200, true);
        this.empresa = Campos.texto(d.empresa(), "a empresa", 200, false);
        this.documento = Campos.documento(d.documento());
        this.cargo = Campos.texto(d.cargo(), "o cargo", 100, false);
        this.email = Campos.email(d.email());
        this.telefone = Campos.telefone(d.telefone(), "o telefone");
        this.whatsapp = Campos.telefone(d.whatsapp(), "o WhatsApp");
        if (d.canal() == null) {
            throw new IllegalArgumentException("Informe o canal de origem do lead");
        }
        this.canal = d.canal();
        this.campanha = Campos.texto(d.campanha(), "a campanha", 150, false);
        this.valorEstimado = Campos.valor(d.valorEstimado());
        this.observacoes = Campos.texto(d.observacoes(), "as observações", 2000, false);
    }

    /**
     * Muda o estágio. Perdido exige o motivo; sair de Perdido o apaga. Lead já convertido em empresa não sai de
     * Ganho. Devolve o estágio anterior, ou vazio se nada mudou.
     */
    public Optional<EstagioDoLead> moverPara(EstagioDoLead novo, String motivo, String usuario, Instant agora) {
        if (novo == null) {
            throw new IllegalArgumentException("Informe o estágio");
        }
        if (novo == estagio) {
            return Optional.empty();
        }
        if (empresaId != null) {
            throw new IllegalStateException("Este lead já virou empresa e fica como Ganho");
        }
        String m = Campos.texto(motivo, "o motivo", 1000, novo == EstagioDoLead.PERDIDO);
        EstagioDoLead anterior = estagio;
        this.estagio = novo;
        this.estagioDesde = agora;
        this.motivoPerda = novo == EstagioDoLead.PERDIDO ? m : null;
        tocar(usuario, agora);
        return Optional.of(anterior);
    }

    public void atribuir(Pessoa responsavel, String usuario, Instant agora) {
        this.responsavel = responsavel;
        tocar(usuario, agora);
    }

    /** O lead virou a empresa {@code empresaId}: passa a Ganho (se ainda não estava). Só uma vez. */
    public boolean converter(UUID empresaId, String usuario, Instant agora) {
        if (empresaId == null) {
            throw new IllegalArgumentException("Informe a empresa");
        }
        if (this.empresaId != null) {
            throw new IllegalStateException("Este lead já foi convertido em empresa");
        }
        if (estagio == EstagioDoLead.PERDIDO) {
            throw new IllegalStateException("Lead perdido não vira empresa: mova-o de volta ao funil antes");
        }
        boolean mudouEstagio = estagio != EstagioDoLead.GANHO;
        this.empresaId = empresaId;
        if (mudouEstagio) {
            this.estagio = EstagioDoLead.GANHO;
            this.estagioDesde = agora;
        }
        tocar(usuario, agora);
        return mudouEstagio;
    }

    private void tocar(String usuario, Instant agora) {
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    public Dados dados() {
        return new Dados(nome, empresa, documento, cargo, email, telefone, whatsapp, canal, campanha, valorEstimado,
                observacoes);
    }

    public UUID id() { return id; }
    public String nome() { return nome; }
    public String empresa() { return empresa; }
    public String documento() { return documento; }
    public String cargo() { return cargo; }
    public String email() { return email; }
    public String telefone() { return telefone; }
    public String whatsapp() { return whatsapp; }
    public Canal canal() { return canal; }
    public String campanha() { return campanha; }
    public String idExterno() { return idExterno; }
    /** Parâmetros UTM de quando o lead chegou; nulo no cadastro manual. */
    public Origem origem() { return origem; }
    /** Em aberto: ainda no funil, nem ganho nem perdido. */
    public boolean emAberto() { return estagio != EstagioDoLead.GANHO && estagio != EstagioDoLead.PERDIDO; }
    public BigDecimal valorEstimado() { return valorEstimado; }
    public String observacoes() { return observacoes; }
    public EstagioDoLead estagio() { return estagio; }
    public Instant estagioDesde() { return estagioDesde; }
    public String motivoPerda() { return motivoPerda; }
    public Pessoa responsavel() { return responsavel; }
    public UUID empresaId() { return empresaId; }
    public Instant criadoEm() { return criadoEm; }
    public String criadoPor() { return criadoPor; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    public long versao() { return versao; }
}
