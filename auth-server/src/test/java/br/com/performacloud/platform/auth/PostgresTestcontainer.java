package br.com.performacloud.platform.auth;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Banco dos testes de integração. Por padrão sobe um Postgres no Testcontainers (como na CI). Quem não tem Docker
 * pode apontar para um Postgres local vazio com {@code TEST_PG_URL}, {@code TEST_PG_USER} e {@code TEST_PG_PASSWORD}.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestcontainer {

    @Bean
    @ServiceConnection
    @ConditionalOnExpression("#{systemEnvironment['TEST_PG_URL'] == null}")
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:16-alpine");
    }

    @Bean
    @ConditionalOnExpression("#{systemEnvironment['TEST_PG_URL'] != null}")
    DynamicPropertyRegistrar postgresLocal() {
        return registry -> {
            registry.add("spring.datasource.url", () -> System.getenv("TEST_PG_URL"));
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("TEST_PG_USER", "postgres"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("TEST_PG_PASSWORD", ""));
        };
    }
}
