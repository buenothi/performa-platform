package br.com.performacloud.platform.auth.usuarios;

import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.auth.config.AuthProperties;

/**
 * Cria o tenant da Performa e o primeiro {@code PERFORMA_ADMIN} na primeira subida, se configurado
 * e se ainda não existir nenhum usuário do tenant operador. Depois disso não faz nada.
 */
@Component
@Order(10)
class BootstrapAdminRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminRunner.class);

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties properties;

    BootstrapAdminRunner(JdbcClient jdbc, PasswordEncoder passwordEncoder, AuthProperties properties) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AuthProperties.Bootstrap bootstrap = properties.bootstrap();
        if (!bootstrap.configured()) {
            return;
        }
        UUID operador = jdbc.sql("select id from identidade.tenant where tipo = 'OPERADOR'")
                .query(UUID.class).optional()
                .orElseGet(() -> {
                    UUID id = UUID.randomUUID();
                    jdbc.sql("insert into identidade.tenant (id, slug, nome, tipo) values (:id, 'performa', 'Performa Cloud', 'OPERADOR')")
                            .param("id", id).update();
                    return id;
                });
        Integer usuariosDoOperador = jdbc.sql("select count(*) from identidade.associacao where tenant_id = :t")
                .param("t", operador).query(Integer.class).single();
        if (usuariosDoOperador > 0) {
            return;
        }
        UUID usuario = UUID.randomUUID();
        jdbc.sql("""
                insert into identidade.usuario (id, email, nome, senha_hash, ativo)
                values (:id, :email, :nome, :senha, true)
                """)
                .param("id", usuario)
                .param("email", bootstrap.adminEmail().trim().toLowerCase(Locale.ROOT))
                .param("nome", bootstrap.adminName() == null ? "Administrador" : bootstrap.adminName())
                .param("senha", passwordEncoder.encode(bootstrap.adminPassword()))
                .update();
        jdbc.sql("insert into identidade.associacao (usuario_id, tenant_id, papeis) values (:u, :t, array['PERFORMA_ADMIN'])")
                .param("u", usuario).param("t", operador).update();
        log.info("Primeiro administrador do Service Manager criado; troque a senha inicial no primeiro acesso");
    }
}
