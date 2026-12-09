package br.com.performacloud.platform.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest(properties = {
        "performa.auth.issuer=http://auth.test",
        "performa.auth.bootstrap.admin-email=Admin@Performa.test",
        "performa.auth.bootstrap.admin-password=senha-inicial-forte",
        "SERVICE_MANAGER_CLIENT_SECRET=segredo-sm",
        "SMART_CLOUD_CLIENT_SECRET=segredo-sc",
        "SERVICE_MANAGER_URL=http://manager.test",
        "SMART_CLOUD_URL=http://smartcloud.test"
})
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
class FluxoAutorizacaoIT {

    private static final String ADMIN = "admin@performa.test";
    private static final String CLIENTE = "dona@escritorio.test";
    private static final UUID TENANT_CLIENTE = UUID.fromString("0193a7c2-0000-7000-8000-000000000001");

    @Autowired
    MockMvc mvc;

    @Autowired
    UserDetailsService users;

    @Autowired
    void criarUsuarioCliente(JdbcClient jdbc, PasswordEncoder encoder) {
        if (jdbc.sql("select count(*) from identidade.usuario where email = :e").param("e", CLIENTE).query(Integer.class).single() > 0) {
            return;
        }
        UUID usuario = UUID.randomUUID();
        jdbc.sql("insert into identidade.tenant (id, slug, nome, tipo) values (:id, 'escritorio-exemplo', 'Escritório Exemplo', 'CLIENTE')")
                .param("id", TENANT_CLIENTE).update();
        jdbc.sql("insert into identidade.usuario (id, email, nome, senha_hash) values (:id, :e, 'Dona', :s)")
                .param("id", usuario).param("e", CLIENTE).param("s", encoder.encode("outra-senha")).update();
        jdbc.sql("insert into identidade.associacao (usuario_id, tenant_id, papeis) values (:u, :t, array['CLIENTE_ADMIN'])")
                .param("u", usuario).param("t", TENANT_CLIENTE).update();
    }

    @Test
    void publicaDiscoveryOidcComIssuerConfigurado() throws Exception {
        mvc.perform(get("/.well-known/openid-configuration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issuer").value("http://auth.test"));
    }

    @Test
    void loginLocalAceitaSenhaCorretaERecusaErrada() throws Exception {
        mvc.perform(post("/login").param("email", ADMIN).param("senha", "senha-inicial-forte").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(r -> assertThat(r.getResponse().getRedirectedUrl()).doesNotContain("error"));
        mvc.perform(post("/login").param("email", ADMIN).param("senha", "errada").with(csrf()))
                .andExpect(r -> assertThat(r.getResponse().getRedirectedUrl()).contains("/login?error"));
    }

    @Test
    void timePerformaRecebeTokenComTenantOperadorNoServiceManager() throws Exception {
        String accessToken = fluxoAuthorizationCode(ADMIN, "service-manager-bff", "segredo-sm", "http://manager.test");

        String payload = new String(Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat((String) JsonPath.read(payload, "$.tenant_type")).isEqualTo("OPERADOR");
        assertThat((String) JsonPath.read(payload, "$.tid")).isNotBlank();
        assertThat((List<String>) JsonPath.read(payload, "$.roles")).containsExactly("PERFORMA_ADMIN");
        assertThat((String) JsonPath.read(payload, "$.email")).isEqualTo(ADMIN);
        assertThat((String) JsonPath.read(payload, "$.name")).isNotBlank();
        assertThat((String) JsonPath.read(payload, "$.iss")).isEqualTo("http://auth.test");
    }

    @Test
    void raizDoAuthServerLevaAoServiceManager() throws Exception {
        // Quem abre o endereço do Auth Server direto (ou faz login sem vir de uma aplicação) não pode cair num 404.
        mvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://manager.test/"));
    }

    @Test
    void userinfoAtendeOTokenEmitido() throws Exception {
        // O BFF chama o /userinfo logo após o login; ele relê a autorização salva no banco (JSON),
        // então os claims precisam sobreviver à desserialização com a lista de tipos permitidos.
        String accessToken = fluxoAuthorizationCode(ADMIN, "service-manager-bff", "segredo-sm", "http://manager.test");

        mvc.perform(get("/userinfo").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub").isNotEmpty());
    }

    @Test
    void clienteRecebeTokenDoProprioTenantNoSmartCloud() throws Exception {
        String accessToken = fluxoAuthorizationCode(CLIENTE, "smart-cloud-bff", "segredo-sc", "http://smartcloud.test");

        String payload = new String(Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat((String) JsonPath.read(payload, "$.tenant_type")).isEqualTo("CLIENTE");
        assertThat((String) JsonPath.read(payload, "$.tid")).isEqualTo(TENANT_CLIENTE.toString());
        assertThat((String) JsonPath.read(payload, "$.name")).isEqualTo("Dona");
    }

    @Test
    void clienteNaoEntraNoServiceManager() throws Exception {
        UserDetails cliente = users.loadUserByUsername(CLIENTE);
        Pkce pkce = Pkce.novo();
        String code = autorizar(cliente, "service-manager-bff", "http://manager.test", pkce);

        mvc.perform(post("/oauth2/token")
                        .with(httpBasic("service-manager-bff", "segredo-sm"))
                        .param("grant_type", "authorization_code")
                        .param("code", code)
                        .param("redirect_uri", "http://manager.test/login/oauth2/code/performa")
                        .param("code_verifier", pkce.verifier()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("access_denied"));
    }

    private String fluxoAuthorizationCode(String email, String clientId, String secret, String baseUrl) throws Exception {
        UserDetails usuario = users.loadUserByUsername(email);
        Pkce pkce = Pkce.novo();
        String code = autorizar(usuario, clientId, baseUrl, pkce);

        MvcResult token = mvc.perform(post("/oauth2/token")
                        .with(httpBasic(clientId, secret))
                        .param("grant_type", "authorization_code")
                        .param("code", code)
                        .param("redirect_uri", baseUrl + "/login/oauth2/code/performa")
                        .param("code_verifier", pkce.verifier()))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(token.getResponse().getContentAsString(), "$.access_token");
    }

    private String autorizar(UserDetails usuario, String clientId, String baseUrl, Pkce pkce) throws Exception {
        MvcResult authorize = mvc.perform(get("/oauth2/authorize")
                        .with(authentication(loginComSenha(usuario)))
                        .queryParam("response_type", "code")
                        .queryParam("client_id", clientId)
                        .queryParam("scope", "openid profile")
                        .queryParam("state", "xyz")
                        .queryParam("redirect_uri", baseUrl + "/login/oauth2/code/performa")
                        .queryParam("code_challenge", pkce.challenge())
                        .queryParam("code_challenge_method", "S256"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String location = authorize.getResponse().getRedirectedUrl();
        String code = UriComponentsBuilder.fromUriString(location).build().getQueryParams().getFirst("code");
        assertThat(code).as("redirect: %s", location).isNotBlank();
        return code;
    }

    /** Igual ao que o form login produz: principal + papéis + fator "senha" com instante de autenticação. */
    private static Authentication loginComSenha(UserDetails usuario) {
        List<GrantedAuthority> authorities = new ArrayList<>(usuario.getAuthorities());
        authorities.add(FactorGrantedAuthority.withAuthority(FactorGrantedAuthority.PASSWORD_AUTHORITY)
                .issuedAt(Instant.now()).build());
        return UsernamePasswordAuthenticationToken.authenticated(usuario, null, authorities);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor csrf() {
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf();
    }

    private record Pkce(String verifier, String challenge) {

        static Pkce novo() throws Exception {
            byte[] bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
            String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return new Pkce(verifier, Base64.getUrlEncoder().withoutPadding().encodeToString(digest));
        }
    }
}
