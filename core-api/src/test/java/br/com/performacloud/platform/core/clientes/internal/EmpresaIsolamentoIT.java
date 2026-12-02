package br.com.performacloud.platform.core.clientes.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.shared.Permissoes;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * Isolamento por tenant de ponta a ponta: API, permissões e Row Level Security no Postgres.
 * A aplicação conecta com o papel {@code performa_app} (sem privilégio de dono), como em produção.
 */
@SpringBootTest
@AutoConfigureMockMvc
class EmpresaIsolamentoIT {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registry.add("spring.flyway.user", POSTGRES::getUsername);
        registry.add("spring.flyway.password", POSTGRES::getPassword);
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "performa_app");
        registry.add("spring.datasource.password", () -> "performa_app");
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> "http://auth.test");
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    void operadorCadastraEClienteSoEnxergaAPropriaEmpresa() throws Exception {
        UUID empresaA = criarEmpresa("11222333000181", "Escritório A Advogados");
        UUID empresaB = criarEmpresa("44555666000181", "Clínica B");

        // O time Performa vê as duas.
        mvc.perform(get("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.hasItems(empresaA.toString(), empresaB.toString())));

        // O cliente A vê só a própria empresa...
        mvc.perform(get("/api/v1/minha-empresa").with(cliente(empresaA, "CLIENTE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(empresaA.toString()))
                .andExpect(jsonPath("$.razaoSocial").value("Escritório A Advogados"));

        // ...e não tem acesso às rotas do time Performa.
        mvc.perform(get("/api/v1/empresas/" + empresaB).with(cliente(empresaA, "CLIENTE_ADMIN")))
                .andExpect(status().isForbidden());

        // Mesmo uma consulta sem filtro, no contexto do cliente A, só retorna a empresa A (Row Level Security).
        List<UUID> visiveisParaA = new TenantContext(empresaA, TipoTenant.CLIENTE, "teste").executar(() ->
                jdbc.sql("select id from clientes.empresa").query(UUID.class).list());
        assertThat(visiveisParaA).containsExactly(empresaA);

        // Sem contexto de tenant, nada aparece.
        assertThat(jdbc.sql("select count(*) from clientes.empresa").query(Integer.class).single()).isZero();
    }

    @Test
    void criacaoDeEmpresaVaiParaAAuditoria() throws Exception {
        UUID empresa = criarEmpresa("52998224725", "Pessoa Física Exemplo");

        Instant limite = Instant.now().plus(Duration.ofSeconds(10));
        Integer eventos = 0;
        while (Instant.now().isBefore(limite) && eventos == 0) {
            eventos = jdbc.sql("select count(*) from auditoria.evento_auditoria where recurso_id = :id and acao = 'EMPRESA_CRIADA'")
                    .param("id", empresa).query(Integer.class).single();
            Thread.sleep(100);
        }
        assertThat(eventos).isEqualTo(1);
    }

    @Test
    void recusaDocumentoDuplicadoOuInvalidoComProblemDetails() throws Exception {
        criarEmpresa("06990590000123", "Primeira");

        mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"06.990.590/0001-23\",\"razaoSocial\":\"Repetida\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Documento já cadastrado"));

        mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"12345678000100\",\"razaoSocial\":\"Inválida\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void atualizacaoExigeVersaoAtual() throws Exception {
        UUID empresa = criarEmpresa("33000167000101", "Antes");

        mvc.perform(put("/api/v1/empresas/" + empresa).with(operador("PERFORMA_COMERCIAL"))
                        .header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razaoSocial\":\"Depois\",\"qtdUsuarios\":12}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.razaoSocial").value("Depois"));

        mvc.perform(put("/api/v1/empresas/" + empresa).with(operador("PERFORMA_COMERCIAL"))
                        .header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razaoSocial\":\"Conflito\"}"))
                .andExpect(status().isPreconditionFailed());
    }

    @Test
    void leitorDoTimeNaoCadastra() throws Exception {
        mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_TECNICO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"11444777000161\",\"razaoSocial\":\"Sem permissão\"}"))
                .andExpect(status().isForbidden());
    }

    private UUID criarEmpresa(String documento, String razaoSocial) throws Exception {
        String body = mvc.perform(post("/api/v1/empresas").with(operador("PERFORMA_COMERCIAL"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documento\":\"" + documento + "\",\"razaoSocial\":\"" + razaoSocial
                                + "\",\"segmento\":\"ADVOCACIA\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private static final UUID TENANT_PERFORMA = UUID.fromString("0193a7c2-0000-7000-8000-00000000beef");

    private static JwtRequestPostProcessor operador(String papel) {
        return token(TENANT_PERFORMA, TipoTenant.OPERADOR, papel);
    }

    private static JwtRequestPostProcessor cliente(UUID tenant, String papel) {
        return token(tenant, TipoTenant.CLIENTE, papel);
    }

    /** Mesmo mapeamento papel → authorities da aplicação (SecurityConfig). */
    private static JwtRequestPostProcessor token(UUID tenant, TipoTenant tipo, String papel) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + papel));
        Permissoes.de(List.of(papel)).forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
        return jwt().jwt(j -> j.subject(UUID.randomUUID().toString())
                        .claim("tid", tenant.toString())
                        .claim("tenant_type", tipo.name())
                        .claim("roles", List.of(papel)))
                .authorities(authorities);
    }
}
