package br.com.performacloud.platform.auth.usuarios;

import java.sql.Array;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Login local por e-mail. O {@code username} do principal é o id do usuário (vira o {@code sub} do token),
 * nunca o e-mail, para que trocar o e-mail não quebre vínculos.
 *
 * <p>MVP: o tenant ativo é a primeira associação do usuário. A escolha de tenant na tela de login entra
 * quando houver usuários com mais de uma associação.
 */
@Service
public class UsuarioUserDetailsService implements UserDetailsService {

    private final JdbcClient jdbc;

    public UsuarioUserDetailsService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        String normalizado = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        UsuarioRow usuario = jdbc.sql("""
                        select id, senha_hash, ativo from identidade.usuario where email = :email
                        """)
                .param("email", normalizado)
                .query((rs, i) -> new UsuarioRow(rs.getObject("id", UUID.class), rs.getString("senha_hash"), rs.getBoolean("ativo")))
                .optional()
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado"));

        AssociacaoRow associacao = jdbc.sql("""
                        select a.tenant_id, t.tipo, a.papeis
                          from identidade.associacao a
                          join identidade.tenant t on t.id = a.tenant_id
                         where a.usuario_id = :usuario
                         order by a.criado_em
                         limit 1
                        """)
                .param("usuario", usuario.id())
                .query((rs, i) -> new AssociacaoRow(
                        rs.getObject("tenant_id", UUID.class),
                        TipoTenant.valueOf(rs.getString("tipo")),
                        papeis(rs.getArray("papeis"))))
                .optional()
                .orElseThrow(() -> new UsernameNotFoundException("Usuário sem empresa associada"));

        return User.withUsername(usuario.id().toString())
                .password(usuario.senhaHash() == null ? "{noop}" + UUID.randomUUID() : usuario.senhaHash())
                .disabled(!usuario.ativo())
                .authorities(TenantAuthorities.of(associacao.tenantId(), associacao.tipo(), associacao.papeis()))
                .build();
    }

    private static List<String> papeis(Array array) throws SQLException {
        return array == null ? List.of() : Arrays.asList((String[]) array.getArray());
    }

    private record UsuarioRow(UUID id, String senhaHash, boolean ativo) {
    }

    private record AssociacaoRow(UUID tenantId, TipoTenant tipo, List<String> papeis) {
    }
}
