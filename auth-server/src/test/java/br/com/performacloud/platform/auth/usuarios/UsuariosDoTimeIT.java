package br.com.performacloud.platform.auth.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

import br.com.performacloud.platform.auth.PostgresTestcontainer;

/** Configurações &gt; Usuários: cadastro pelo admin, convite para definir a senha, regras e acesso. */
@SpringBootTest(properties = {
        "performa.auth.issuer=http://auth.test",
        "performa.auth.bootstrap.admin-email=chefe@performa.test",
        "performa.auth.bootstrap.admin-password=senha-inicial-forte",
        "SERVICE_MANAGER_CLIENT_SECRET=segredo-sm",
        "SMART_CLOUD_CLIENT_SECRET=segredo-sc",
        "SERVICE_MANAGER_URL=http://manager.test",
        "SMART_CLOUD_URL=http://smartcloud.test"
})
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
class UsuariosDoTimeIT {

    private static final String API = "/api/v1/usuarios";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PasswordEncoder encoder;

    @Autowired
    JWKSource<SecurityContext> jwkSource;

    @Test
    void adminCadastraUsuarioQueDefineASenhaPeloConvite() throws Exception {
        String email = "nova." + UUID.randomUUID().toString().substring(0, 8) + "@performa.test";
        String corpo = mvc.perform(comoAdmin(post(API)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Ana Lima","email":"%s","papeis":["PERFORMA_COMERCIAL"]}
                                """.formatted(email.toUpperCase())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuario.email").value(email))
                .andExpect(jsonPath("$.usuario.situacao").value("CONVITE_PENDENTE"))
                .andExpect(jsonPath("$.convite.url").value(containsString("http://auth.test/convite/")))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(corpo, "$.usuario.id");
        String link = JsonPath.read(corpo, "$.convite.url");
        String caminho = link.substring("http://auth.test".length());

        // Só o hash do token vai para o banco.
        String token = caminho.substring("/convite/".length());
        assertThat(jdbc.sql("select count(*) from identidade.convite where token_hash = :t").param("t", token)
                .query(Integer.class).single()).isZero();

        mvc.perform(get(caminho)).andExpect(status().isOk()).andExpect(content().string(containsString("Ana Lima")));
        mvc.perform(post(caminho).with(csrf()).param("senha", "curta").param("confirmacao", "curta"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("pelo menos 12 caracteres")));
        mvc.perform(post(caminho).with(csrf()).param("senha", "uma frase bem longa").param("confirmacao", "uma frase bem longa"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Senha criada")));

        String hash = jdbc.sql("select senha_hash from identidade.usuario where id = :id").param("id", UUID.fromString(id))
                .query(String.class).single();
        assertThat(encoder.matches("uma frase bem longa", hash)).isTrue();
        mvc.perform(comoAdmin(get(API + "/" + id))).andExpect(jsonPath("$.situacao").value("ATIVO"));

        // O link vale uma vez só.
        mvc.perform(get(caminho)).andExpect(content().string(containsString("não vale mais")));

        // Duplicado.
        mvc.perform(comoAdmin(post(API)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Outra\",\"email\":\"%s\",\"papeis\":[\"PERFORMA_TECNICO\"]}".formatted(email)))
                .andExpect(status().isConflict());

        // Edita papéis, desativa (o link novo é recusado para desativado) e reativa.
        mvc.perform(comoAdmin(put(API + "/" + id)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Ana Lima Souza\",\"papeis\":[\"PERFORMA_JURIDICO\",\"PERFORMA_COMERCIAL\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Ana Lima Souza"))
                .andExpect(jsonPath("$.papeis[0]").value("PERFORMA_COMERCIAL"))
                .andExpect(jsonPath("$.papeis[1]").value("PERFORMA_JURIDICO"));
        mvc.perform(comoAdmin(post(API + "/" + id + "/acoes/desativar")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("DESATIVADO"));
        mvc.perform(comoAdmin(post(API + "/" + id + "/acoes/gerar-convite"))).andExpect(status().isBadRequest());
        mvc.perform(comoAdmin(post(API + "/" + id + "/acoes/reativar")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("ATIVO"));
        mvc.perform(comoAdmin(post(API + "/" + id + "/acoes/gerar-convite")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.convite.url").isNotEmpty());
    }

    @Test
    void adminNaoSeTrancaForaDoSistema() throws Exception {
        UUID admin = admin();
        mvc.perform(comoAdmin(post(API + "/" + admin + "/acoes/desativar")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Você não pode desativar o seu próprio usuário"));
        mvc.perform(comoAdmin(put(API + "/" + admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Chefe\",\"papeis\":[\"PERFORMA_COMERCIAL\"]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void regrasDeAcessoLimitamDominioEDefinemValidadeDoConvite() throws Exception {
        mvc.perform(comoAdmin(put(API + "/regras-de-acesso")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"validadeConviteHoras\":24,\"dominiosLiberados\":[\"@Performa.test\",\"performa.test\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validadeConviteHoras").value(24))
                .andExpect(jsonPath("$.dominiosLiberados.length()").value(1))
                .andExpect(jsonPath("$.dominiosLiberados[0]").value("performa.test"));
        try {
            mvc.perform(comoAdmin(post(API)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nome\":\"Fora\",\"email\":\"fora@gmail.com\",\"papeis\":[\"PERFORMA_TECNICO\"]}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(containsString("domínio liberado")));
            String corpo = mvc.perform(comoAdmin(post(API)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nome\":\"Dentro\",\"email\":\"dentro.%s@performa.test\",\"papeis\":[\"PERFORMA_TECNICO\"]}"
                                    .formatted(UUID.randomUUID().toString().substring(0, 8))))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            Instant expira = Instant.parse(JsonPath.read(corpo, "$.convite.expiraEm"));
            assertThat(expira).isBetween(Instant.now().plusSeconds(23 * 3600), Instant.now().plusSeconds(25 * 3600));
            mvc.perform(comoAdmin(put(API + "/regras-de-acesso")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"validadeConviteHoras\":0,\"dominiosLiberados\":[]}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(comoAdmin(put(API + "/regras-de-acesso")).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"validadeConviteHoras\":72,\"dominiosLiberados\":[\"não é domínio\"]}"))
                    .andExpect(status().isBadRequest());
        } finally {
            mvc.perform(comoAdmin(put(API + "/regras-de-acesso")).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"validadeConviteHoras\":72,\"dominiosLiberados\":[]}"));
        }
    }

    @Test
    void soAdminDoTimeAcessa() throws Exception {
        mvc.perform(get(API)).andExpect(status().isUnauthorized());
        mvc.perform(get(API).header("Authorization", "Bearer " + token(admin(), "OPERADOR", List.of("PERFORMA_COMERCIAL"), "http://auth.test")))
                .andExpect(status().isForbidden());
        mvc.perform(get(API).header("Authorization", "Bearer " + token(UUID.randomUUID(), "CLIENTE", List.of("PERFORMA_ADMIN"), "http://auth.test")))
                .andExpect(status().isForbidden());
        mvc.perform(get(API).header("Authorization", "Bearer " + token(admin(), "OPERADOR", List.of("PERFORMA_ADMIN"), "http://outro.test")))
                .andExpect(status().isUnauthorized());
        mvc.perform(comoAdmin(get(API + "/papeis"))).andExpect(jsonPath("$[0].codigo").value("PERFORMA_ADMIN"));
    }

    @Test
    void qualquerPessoaDoTimeLeOsNomesDoTime() throws Exception {
        mvc.perform(get(API + "/time").header("Authorization", "Bearer " + token(admin(), "OPERADOR", List.of("PERFORMA_COMERCIAL"), "http://auth.test")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", Matchers.hasItem(admin().toString())))
                .andExpect(jsonPath("$[0].email").doesNotExist());
        mvc.perform(get(API + "/time").header("Authorization", "Bearer " + token(UUID.randomUUID(), "CLIENTE", List.of("CLIENTE_ADMIN"), "http://auth.test")))
                .andExpect(status().isForbidden());
        mvc.perform(post(API).header("Authorization", "Bearer " + token(admin(), "OPERADOR", List.of("PERFORMA_COMERCIAL"), "http://auth.test"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    private MockHttpServletRequestBuilder comoAdmin(MockHttpServletRequestBuilder req) {
        return req.header("Authorization", "Bearer " + token(admin(), "OPERADOR", List.of("PERFORMA_ADMIN"), "http://auth.test"));
    }

    /** O bootstrap só cria admin em banco vazio; com o banco dividido com outros testes, garante o nosso. */
    private UUID admin() {
        return jdbc.sql("select id from identidade.usuario where email = 'chefe@performa.test'").query(UUID.class)
                .optional().orElseGet(() -> {
                    UUID id = UUID.randomUUID();
                    UUID operador = jdbc.sql("select id from identidade.tenant where tipo = 'OPERADOR'").query(UUID.class).single();
                    jdbc.sql("insert into identidade.usuario (id, email, nome, senha_hash) values (:id, 'chefe@performa.test', 'Chefe', :s)")
                            .param("id", id).param("s", encoder.encode("senha-inicial-forte")).update();
                    jdbc.sql("insert into identidade.associacao (usuario_id, tenant_id, papeis) values (:u, :t, array['PERFORMA_ADMIN'])")
                            .param("u", id).param("t", operador).update();
                    return id;
                });
    }

    private String token(UUID sub, String tipo, List<String> papeis, String issuer) {
        Instant agora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject(sub.toString()).issuedAt(agora)
                .expiresAt(agora.plusSeconds(300)).claim("tenant_type", tipo).claim("roles", papeis)
                .claim("tid", UUID.randomUUID().toString()).build();
        return new NimbusJwtEncoder(jwkSource)
                .encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }
}
