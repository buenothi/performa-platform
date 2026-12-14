package br.com.performacloud.platform.auth.usuarios;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Array;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Usuários do time Performa (tenant OPERADOR): cadastro pelo administrador, papéis, desativação e o link de convite
 * com que cada pessoa define a própria senha. A senha nunca passa pelo administrador.
 */
@Service
@Transactional
public class GestaoDeUsuarios {

    /** Mínimo para senha definida pelo próprio usuário (NIST 800-63B: comprimento em vez de regras de composição). */
    public static final int SENHA_MINIMA = 12;

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;
    private final ConfiguracaoDeAcesso acesso;
    private final String issuer;
    private final Clock clock = Clock.systemUTC();

    GestaoDeUsuarios(JdbcClient jdbc, PasswordEncoder passwordEncoder, ConfiguracaoDeAcesso acesso,
                     @Value("${performa.auth.issuer}") String issuer) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.acesso = acesso;
        this.issuer = issuer.endsWith("/") ? issuer.substring(0, issuer.length() - 1) : issuer;
    }

    public enum Situacao { ATIVO, CONVITE_PENDENTE, DESATIVADO }

    public record Usuario(UUID id, String nome, String email, List<String> papeis, Situacao situacao,
                          Instant ultimoAcessoEm, Instant criadoEm, Instant conviteExpiraEm) {
    }

    /** Link para a pessoa definir a senha. A URL só existe nesta resposta: no banco fica o hash do token. */
    public record Convite(String url, Instant expiraEm) {
    }

    public record UsuarioComConvite(Usuario usuario, Convite convite) {
    }

    /** Só o que outra tela precisa para mostrar e escolher uma pessoa do time. */
    public record PessoaDoTime(UUID id, String nome) {
    }

    // ---------------------------------------------------------------- consultas

    @Transactional(readOnly = true)
    public List<Usuario> listar() {
        return jdbc.sql(SELECT + " order by lower(u.nome)")
                .param("operador", operador())
                .query((rs, i) -> linha(rs))
                .list();
    }

    @Transactional(readOnly = true)
    public List<PessoaDoTime> time() {
        return listar().stream().filter(u -> u.situacao() != Situacao.DESATIVADO)
                .map(u -> new PessoaDoTime(u.id(), u.nome())).toList();
    }

    @Transactional(readOnly = true)
    public Usuario buscar(UUID id) {
        return jdbc.sql(SELECT + " and u.id = :id")
                .param("operador", operador()).param("id", id)
                .query((rs, i) -> linha(rs))
                .optional()
                .orElseThrow(() -> new UsuarioNaoEncontrado(id));
    }

    // ---------------------------------------------------------------- comandos do administrador

    public UsuarioComConvite criar(String nome, String email, Set<String> papeis, UUID quem) {
        String n = nome(nome);
        String e = email(email);
        List<String> p = papeis(papeis);
        ConfiguracaoDeAcesso.Regras regras = acesso.atuais();
        if (!regras.permite(e)) {
            throw new RegraDeUsuario("O e-mail precisa ser de um domínio liberado em Configurações > Acesso: "
                    + String.join(", ", regras.dominiosLiberados()), false);
        }
        Integer existe = jdbc.sql("select count(*) from identidade.usuario where email = :e").param("e", e)
                .query(Integer.class).single();
        if (existe > 0) {
            throw new RegraDeUsuario("Já existe um usuário com o e-mail " + e, true);
        }
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into identidade.usuario (id, email, nome, ativo, mfa_exigido) values (:id, :e, :n, true, true)")
                .param("id", id).param("e", e).param("n", n).update();
        jdbc.sql("insert into identidade.associacao (usuario_id, tenant_id, papeis) values (:u, :t, :p)")
                .param("u", id).param("t", operador()).param("p", p.toArray(String[]::new)).update();
        Convite convite = novoConvite(id, quem);
        return new UsuarioComConvite(buscar(id), convite);
    }

    public Usuario atualizar(UUID id, String nome, Set<String> papeis, UUID quem) {
        buscar(id);
        List<String> p = papeis(papeis);
        if (id.equals(quem) && !p.contains(PapeisDoTime.ADMIN)) {
            throw new RegraDeUsuario("Você não pode tirar o papel de administrador de você mesmo", false);
        }
        if (!p.contains(PapeisDoTime.ADMIN)) {
            exigirOutroAdmin(id);
        }
        jdbc.sql("update identidade.usuario set nome = :n, atualizado_em = now() where id = :id")
                .param("n", nome(nome)).param("id", id).update();
        jdbc.sql("update identidade.associacao set papeis = :p where usuario_id = :u and tenant_id = :t")
                .param("p", p.toArray(String[]::new)).param("u", id).param("t", operador()).update();
        encerrarSessoes(id); // papéis novos valem no próximo login
        return buscar(id);
    }

    public Usuario desativar(UUID id, UUID quem) {
        buscar(id);
        if (id.equals(quem)) {
            throw new RegraDeUsuario("Você não pode desativar o seu próprio usuário", false);
        }
        exigirOutroAdmin(id);
        jdbc.sql("update identidade.usuario set ativo = false, atualizado_em = now() where id = :id").param("id", id).update();
        revogarConvites(id);
        encerrarSessoes(id);
        return buscar(id);
    }

    public Usuario reativar(UUID id) {
        buscar(id);
        jdbc.sql("update identidade.usuario set ativo = true, atualizado_em = now() where id = :id").param("id", id).update();
        return buscar(id);
    }

    /** Novo link de convite (para quem perdeu o anterior ou esqueceu a senha). Invalida os links anteriores. */
    public UsuarioComConvite gerarConvite(UUID id, UUID quem) {
        Usuario u = buscar(id);
        if (u.situacao() == Situacao.DESATIVADO) {
            throw new RegraDeUsuario("Reative o usuário antes de gerar um link de acesso", false);
        }
        Convite convite = novoConvite(id, quem);
        return new UsuarioComConvite(buscar(id), convite);
    }

    // ---------------------------------------------------------------- convite (página pública /convite)

    public record ConviteValido(UUID conviteId, UUID usuarioId, String nome, String email) {
    }

    @Transactional(readOnly = true)
    public Optional<ConviteValido> conviteValido(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        return jdbc.sql("""
                        select c.id, u.id as usuario_id, u.nome, u.email
                          from identidade.convite c
                          join identidade.usuario u on u.id = c.usuario_id
                         where c.token_hash = :h and c.usado_em is null and c.revogado_em is null
                           and c.expira_em > :agora and u.ativo
                        """)
                .param("h", hash(token)).param("agora", Timestamp.from(clock.instant()))
                .query((rs, i) -> new ConviteValido(rs.getObject("id", UUID.class), rs.getObject("usuario_id", UUID.class),
                        rs.getString("nome"), rs.getString("email")))
                .optional();
    }

    /** Define a senha pelo link. Devolve vazio se o link não vale mais. */
    public Optional<ConviteValido> definirSenha(String token, String senha) {
        if (senha == null || senha.length() < SENHA_MINIMA) {
            throw new RegraDeUsuario("A senha precisa ter pelo menos " + SENHA_MINIMA + " caracteres", false);
        }
        if (senha.length() > 128) {
            throw new RegraDeUsuario("A senha pode ter no máximo 128 caracteres", false);
        }
        Optional<ConviteValido> convite = conviteValido(token);
        convite.ifPresent(c -> {
            jdbc.sql("update identidade.usuario set senha_hash = :s, atualizado_em = now() where id = :id")
                    .param("s", passwordEncoder.encode(senha)).param("id", c.usuarioId()).update();
            jdbc.sql("update identidade.convite set usado_em = now() where id = :id").param("id", c.conviteId()).update();
            revogarConvites(c.usuarioId());
            encerrarSessoes(c.usuarioId());
        });
        return convite;
    }

    // ---------------------------------------------------------------- apoio

    private Convite novoConvite(UUID usuario, UUID quem) {
        revogarConvites(usuario);
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expira = clock.instant().plus(acesso.atuais().validadeDoConvite());
        jdbc.sql("""
                        insert into identidade.convite (id, usuario_id, token_hash, criado_por, expira_em)
                        values (:id, :u, :h, :quem, :expira)
                        """)
                .param("id", UUID.randomUUID()).param("u", usuario).param("h", hash(token))
                .param("quem", quem).param("expira", Timestamp.from(expira)).update();
        return new Convite(issuer + "/convite/" + token, expira);
    }

    private void revogarConvites(UUID usuario) {
        jdbc.sql("update identidade.convite set revogado_em = now() where usuario_id = :u and usado_em is null and revogado_em is null")
                .param("u", usuario).update();
    }

    /** Derruba as sessões OAuth do usuário: o refresh token deixa de valer e o BFF pede login de novo. */
    private void encerrarSessoes(UUID usuario) {
        jdbc.sql("delete from oauth2_authorization where principal_name = :p").param("p", usuario.toString()).update();
    }

    private void exigirOutroAdmin(UUID saindo) {
        Integer outros = jdbc.sql("""
                        select count(*) from identidade.associacao a join identidade.usuario u on u.id = a.usuario_id
                         where a.tenant_id = :t and u.ativo and u.id <> :id and :admin = any(a.papeis)
                        """)
                .param("t", operador()).param("id", saindo).param("admin", PapeisDoTime.ADMIN)
                .query(Integer.class).single();
        boolean eraAdmin = buscar(saindo).papeis().contains(PapeisDoTime.ADMIN);
        if (eraAdmin && outros == 0) {
            throw new RegraDeUsuario("O time precisa de pelo menos um administrador ativo", false);
        }
    }

    private UUID operador() {
        return jdbc.sql("select id from identidade.tenant where tipo = 'OPERADOR'").query(UUID.class).optional()
                .orElseThrow(() -> new IllegalStateException("Tenant da Performa ainda não existe"));
    }

    private static final String SELECT = """
            select u.id, u.nome, u.email, u.ativo, u.senha_hash is not null as tem_senha, u.ultimo_acesso_em,
                   u.criado_em, a.papeis,
                   (select max(c.expira_em) from identidade.convite c
                     where c.usuario_id = u.id and c.usado_em is null and c.revogado_em is null) as convite_expira_em
              from identidade.usuario u
              join identidade.associacao a on a.usuario_id = u.id and a.tenant_id = :operador
             where true
            """;

    private static Usuario linha(java.sql.ResultSet rs) throws SQLException {
        boolean ativo = rs.getBoolean("ativo");
        boolean temSenha = rs.getBoolean("tem_senha");
        Situacao situacao = !ativo ? Situacao.DESATIVADO : temSenha ? Situacao.ATIVO : Situacao.CONVITE_PENDENTE;
        return new Usuario(rs.getObject("id", UUID.class), rs.getString("nome"), rs.getString("email"),
                papeis(rs.getArray("papeis")), situacao, instante(rs.getTimestamp("ultimo_acesso_em")),
                instante(rs.getTimestamp("criado_em")), instante(rs.getTimestamp("convite_expira_em")));
    }

    private static List<String> papeis(Array array) throws SQLException {
        if (array == null) {
            return List.of();
        }
        List<String> p = new ArrayList<>(Arrays.asList((String[]) array.getArray()));
        List<String> ordem = new ArrayList<>(PapeisDoTime.TODOS.keySet());
        p.sort((a, b) -> Integer.compare(ordem.indexOf(a), ordem.indexOf(b)));
        return p;
    }

    private static Instant instante(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    private static String nome(String nome) {
        if (nome == null || nome.isBlank()) {
            throw new RegraDeUsuario("Informe o nome", false);
        }
        String n = nome.trim();
        if (n.length() > 200) {
            throw new RegraDeUsuario("O nome passa de 200 caracteres", false);
        }
        return n;
    }

    private static String email(String email) {
        String e = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (!e.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+") || e.length() > 320) {
            throw new RegraDeUsuario("E-mail inválido", false);
        }
        return e;
    }

    private static List<String> papeis(Set<String> papeis) {
        if (papeis == null || papeis.isEmpty()) {
            throw new RegraDeUsuario("Escolha pelo menos um papel", false);
        }
        Set<String> validos = new LinkedHashSet<>();
        for (String p : PapeisDoTime.TODOS.keySet()) {
            if (papeis.contains(p)) {
                validos.add(p);
            }
        }
        if (validos.size() != papeis.size()) {
            throw new RegraDeUsuario("Papel desconhecido", false);
        }
        return List.copyOf(validos);
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Regra de negócio violada; {@code conflito} vira 409, o resto 400. */
    public static class RegraDeUsuario extends RuntimeException {
        private final boolean conflito;

        public RegraDeUsuario(String mensagem, boolean conflito) {
            super(mensagem);
            this.conflito = conflito;
        }

        public boolean conflito() {
            return conflito;
        }
    }

    public static class UsuarioNaoEncontrado extends RuntimeException {
        public UsuarioNaoEncontrado(UUID id) {
            super("Usuário " + id + " não encontrado no time Performa");
        }
    }
}
