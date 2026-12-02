package br.com.performacloud.platform.bff;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = "BFF_CLIENT_SECRET=segredo-de-teste")
@AutoConfigureMockMvc
@Import(BffSegurancaIT.Redis.class)
class BffSegurancaIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class Redis {

        @Bean
        @ServiceConnection(name = "redis")
        GenericContainer<?> redis() {
            return new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
        }
    }

    @Autowired
    MockMvc mvc;

    @Test
    void paginaSemSessaoVaiParaOLoginNoAuthServer() throws Exception {
        mvc.perform(get("/empresas"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/oauth2/authorization/performa"));
    }

    @Test
    void apiSemSessaoRecebe401() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void healthEhPublico() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
    }

    @Test
    void inicioDoLoginRedirecionaParaOAuthServerComPkce() throws Exception {
        mvc.perform(get("/oauth2/authorization/performa"))
                .andExpect(status().is3xxRedirection())
                .andExpect(r -> org.assertj.core.api.Assertions.assertThat(r.getResponse().getRedirectedUrl())
                        .startsWith("http://localhost:9000/oauth2/authorize")
                        .contains("client_id=service-manager-bff")
                        .contains("code_challenge="));
    }

    @Test
    void logoutDoSpaDevolve202ComEndSessionDoAuthServer() throws Exception {
        mvc.perform(post("/logout").with(csrf()).with(oidcLogin().idToken(t -> t.tokenValue("id-token-x"))))
                .andExpect(status().isAccepted())
                .andExpect(r -> org.assertj.core.api.Assertions.assertThat(r.getResponse().getHeader("Location"))
                        .startsWith("http://localhost:9000/connect/logout?id_token_hint=id-token-x")
                        .contains("post_logout_redirect_uri=http://localhost/"));
    }

    @Test
    void logoutSemCsrfEhRecusado() throws Exception {
        mvc.perform(post("/logout").with(oidcLogin())).andExpect(status().isForbidden());
    }
}
