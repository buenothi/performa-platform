package br.com.performacloud.platform.core;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Banco dos testes de integração. Por padrão sobe um Postgres no Testcontainers (como na CI). Quem não tem Docker
 * pode apontar para um Postgres local vazio com {@code TEST_PG_URL}, {@code TEST_PG_USER} e {@code TEST_PG_PASSWORD}.
 * A aplicação conecta com o papel {@code performa_app} (sem privilégio de dono), como em produção.
 */
public final class BancoDeTeste {

    private static PostgreSQLContainer container;

    private BancoDeTeste() {
    }

    public static synchronized void registrar(DynamicPropertyRegistry registry) {
        String url = System.getenv("TEST_PG_URL");
        String usuario = System.getenv().getOrDefault("TEST_PG_USER", "postgres");
        String senha = System.getenv().getOrDefault("TEST_PG_PASSWORD", "");
        if (url == null) {
            if (container == null) {
                container = new PostgreSQLContainer("postgres:16-alpine");
                container.start();
            }
            url = container.getJdbcUrl();
            usuario = container.getUsername();
            senha = container.getPassword();
        }
        String jdbcUrl = url;
        String dono = usuario;
        String senhaDono = senha;
        registry.add("spring.flyway.url", () -> jdbcUrl);
        registry.add("spring.flyway.user", () -> dono);
        registry.add("spring.flyway.password", () -> senhaDono);
        registry.add("spring.datasource.url", () -> jdbcUrl);
        registry.add("spring.datasource.username", () -> "performa_app");
        registry.add("spring.datasource.password", () -> "performa_app");
        // O Spring guarda em cache um contexto por combinação de configuração dos testes, cada um com seu pool.
        // Com o pool padrão (10) os contextos passam do limite de 100 conexões do Postgres; 3 por contexto basta.
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "3");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "1");
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> "http://auth.test");
        // Cada combinação de propriedades vira um contexto do Spring guardado em cache, com o próprio pool. Com o pool
        // padrão (10) e uma dúzia de contextos, o Postgres de teste passa das 100 conexões e recusa as novas.
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "3");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "1");
    }
}
