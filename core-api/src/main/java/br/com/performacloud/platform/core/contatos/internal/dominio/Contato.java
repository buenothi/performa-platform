package br.com.performacloud.platform.core.contatos.internal.dominio;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Pessoa ligada a uma empresa cliente, sem dependência de framework. O tenant é a própria empresa.
 * Remover um contato anonimiza (LGPD): os dados pessoais somem, o registro fica para o histórico.
 */
public final class Contato {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    public static final String NOME_ANONIMO = "Contato removido";

    private final UUID id;
    private final UUID empresaId;
    private String nome;
    private String cpf;
    private String email;
    private String telefone;
    private String whatsapp;
    private String cargo;
    private EnumSet<PapelContato> papeis = EnumSet.noneOf(PapelContato.class);
    private final String usuarioId;
    private Instant consentimentoComunicacaoEm;
    private Instant excluidoEm;
    private final Instant criadoEm;
    private final String criadoPor;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    private Contato(UUID id, UUID empresaId, String usuarioId, Instant criadoEm, String criadoPor, long versao) {
        this.id = Objects.requireNonNull(id);
        this.empresaId = Objects.requireNonNull(empresaId);
        this.usuarioId = usuarioId;
        this.criadoEm = criadoEm;
        this.criadoPor = criadoPor;
        this.versao = versao;
    }

    public static Contato novo(UUID id, UUID empresaId, DadosContato dados, String usuario, Instant agora) {
        Contato c = new Contato(id, empresaId, null, agora, usuario, 0);
        c.atualizar(dados, usuario, agora);
        return c;
    }

    /** Reconstrói um contato já guardado, sem revalidar. */
    public static Contato reconstituir(UUID id, UUID empresaId, String nome, String cpf, String email,
                                       String telefone, String whatsapp, String cargo, Set<PapelContato> papeis,
                                       String usuarioId, Instant consentimentoComunicacaoEm, Instant excluidoEm,
                                       Instant criadoEm, String criadoPor, Instant atualizadoEm,
                                       String atualizadoPor, long versao) {
        Contato c = new Contato(id, empresaId, usuarioId, criadoEm, criadoPor, versao);
        c.nome = nome;
        c.cpf = cpf;
        c.email = email;
        c.telefone = telefone;
        c.whatsapp = whatsapp;
        c.cargo = cargo;
        c.papeis = copiar(papeis);
        c.consentimentoComunicacaoEm = consentimentoComunicacaoEm;
        c.excluidoEm = excluidoEm;
        c.atualizadoEm = atualizadoEm;
        c.atualizadoPor = atualizadoPor;
        return c;
    }

    public void atualizar(DadosContato d, String usuario, Instant agora) {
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
        this.papeis = copiar(d.papeis());
        if (d.consentimentoComunicacao() && consentimentoComunicacaoEm == null) {
            this.consentimentoComunicacaoEm = agora;
        } else if (!d.consentimentoComunicacao()) {
            this.consentimentoComunicacaoEm = null;
        }
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    /** LGPD: apaga os dados pessoais, mas mantém o registro para o histórico de contratos assinados. */
    public void anonimizar(String usuario, Instant agora) {
        this.nome = NOME_ANONIMO;
        this.cpf = null;
        this.email = null;
        this.telefone = null;
        this.whatsapp = null;
        this.cargo = null;
        this.papeis = EnumSet.noneOf(PapelContato.class);
        this.consentimentoComunicacaoEm = null;
        this.excluidoEm = agora;
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    /** Nomes dos papéis em ordem fixa, para eventos e auditoria. */
    public List<String> nomesDosPapeis() {
        return papeis.stream().map(Enum::name).toList();
    }

    private static EnumSet<PapelContato> copiar(Set<PapelContato> papeis) {
        return papeis == null || papeis.isEmpty() ? EnumSet.noneOf(PapelContato.class) : EnumSet.copyOf(papeis);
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

    public UUID id() { return id; }
    public UUID empresaId() { return empresaId; }
    public String nome() { return nome; }
    public String cpf() { return cpf; }
    public String email() { return email; }
    public String telefone() { return telefone; }
    public String whatsapp() { return whatsapp; }
    public String cargo() { return cargo; }
    public Set<PapelContato> papeis() { return EnumSet.copyOf(papeis); }
    public String usuarioId() { return usuarioId; }
    public Instant consentimentoComunicacaoEm() { return consentimentoComunicacaoEm; }
    public Instant excluidoEm() { return excluidoEm; }
    public Instant criadoEm() { return criadoEm; }
    public String criadoPor() { return criadoPor; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    public long versao() { return versao; }

    public record DadosContato(String nome, String cpf, String email, String telefone, String whatsapp, String cargo,
                               Set<PapelContato> papeis, boolean consentimentoComunicacao) {
    }
}
