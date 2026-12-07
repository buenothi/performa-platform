package br.com.performacloud.platform.core.contatos.internal;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Pessoa ligada a uma empresa cliente. O {@code tenant_id} é o id da empresa. */
@Entity
@Table(schema = "contatos", name = "contato")
public class Contato {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    static final String NOME_ANONIMO = "Contato removido";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private UUID empresaId;

    @Column(nullable = false)
    private String nome;

    private String cpf;

    private String email;

    private String telefone;

    private String whatsapp;

    private String cargo;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false, columnDefinition = "varchar(20)[]")
    private String[] papeis = new String[0];

    @Column(name = "usuario_id")
    private String usuarioId;

    @Column(name = "consentimento_comunicacao_em")
    private Instant consentimentoComunicacaoEm;

    @Column(name = "excluido_em")
    private Instant excluidoEm;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    @Column(name = "criado_por", nullable = false, updatable = false)
    private String criadoPor;

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm;

    @Column(name = "atualizado_por", nullable = false)
    private String atualizadoPor;

    @Version
    private long versao;

    protected Contato() {
        // JPA
    }

    static Contato novo(UUID id, UUID empresaId, DadosContato dados, String usuario, Instant agora) {
        Contato c = new Contato();
        c.id = id;
        c.empresaId = empresaId;
        c.tenantId = empresaId;
        c.criadoEm = agora;
        c.criadoPor = usuario;
        c.atualizar(dados, usuario, agora);
        return c;
    }

    void atualizar(DadosContato d, String usuario, Instant agora) {
        if (excluidoEm != null) {
            throw new IllegalArgumentException("Contato removido não pode ser editado");
        }
        if (d.nome() == null || d.nome().isBlank()) {
            throw new IllegalArgumentException("Nome do contato obrigatório");
        }
        String emailNormalizado = opcional(d.email());
        if (emailNormalizado != null) {
            emailNormalizado = emailNormalizado.toLowerCase(Locale.ROOT);
            if (!EMAIL.matcher(emailNormalizado).matches()) {
                throw new IllegalArgumentException("E-mail inválido");
            }
        }
        String tel = telefone(d.telefone(), "Telefone");
        String zap = telefone(d.whatsapp(), "WhatsApp");
        if (emailNormalizado == null && tel == null && zap == null) {
            throw new IllegalArgumentException("Informe pelo menos um meio de contato: e-mail, telefone ou WhatsApp");
        }
        this.nome = d.nome().trim();
        this.cpf = d.cpf() == null || d.cpf().isBlank() ? null : Cpf.validar(d.cpf());
        this.email = emailNormalizado;
        this.telefone = tel;
        this.whatsapp = zap;
        this.cargo = opcional(d.cargo());
        this.papeis = ordenar(d.papeis());
        if (d.consentimentoComunicacao() && consentimentoComunicacaoEm == null) {
            this.consentimentoComunicacaoEm = agora;
        } else if (!d.consentimentoComunicacao()) {
            this.consentimentoComunicacaoEm = null;
        }
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    /** LGPD: apaga os dados pessoais, mas mantém o registro para o histórico de contratos assinados. */
    void anonimizar(String usuario, Instant agora) {
        this.nome = NOME_ANONIMO;
        this.cpf = null;
        this.email = null;
        this.telefone = null;
        this.whatsapp = null;
        this.cargo = null;
        this.papeis = new String[0];
        this.consentimentoComunicacaoEm = null;
        this.excluidoEm = agora;
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    private static String[] ordenar(Collection<PapelContato> papeis) {
        if (papeis == null || papeis.isEmpty()) {
            return new String[0];
        }
        return EnumSet.copyOf(papeis).stream().map(Enum::name).toArray(String[]::new);
    }

    /** Telefone brasileiro só com dígitos: DDD + número (10 ou 11), com ou sem o 55 na frente. */
    private static String telefone(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String d = valor.replaceAll("\\D", "");
        if (d.length() == 12 || d.length() == 13) {
            if (!d.startsWith("55")) {
                throw new IllegalArgumentException(campo + " inválido");
            }
            d = d.substring(2);
        }
        if (d.length() != 10 && d.length() != 11) {
            throw new IllegalArgumentException(campo + " deve ter DDD e número");
        }
        return d;
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public String getNome() { return nome; }
    public String getCpf() { return cpf; }
    public String getEmail() { return email; }
    public String getTelefone() { return telefone; }
    public String getWhatsapp() { return whatsapp; }
    public String getCargo() { return cargo; }
    public String getUsuarioId() { return usuarioId; }
    public Instant getConsentimentoComunicacaoEm() { return consentimentoComunicacaoEm; }
    public Instant getExcluidoEm() { return excluidoEm; }
    public Instant getCriadoEm() { return criadoEm; }
    public Instant getAtualizadoEm() { return atualizadoEm; }
    public long getVersao() { return versao; }

    public Set<PapelContato> getPapeis() {
        Set<PapelContato> s = EnumSet.noneOf(PapelContato.class);
        Arrays.stream(papeis).map(PapelContato::valueOf).forEach(s::add);
        return s;
    }

    List<String> nomesDosPapeis() {
        return List.of(papeis);
    }

    record DadosContato(String nome, String cpf, String email, String telefone, String whatsapp, String cargo,
                        Set<PapelContato> papeis, boolean consentimentoComunicacao) {
    }
}
