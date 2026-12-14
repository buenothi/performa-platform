package br.com.performacloud.platform.core.arquivos.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.S3Falso;
import br.com.performacloud.platform.core.arquivos.Arquivos;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/**
 * Do banco para um S3 compatível: escolher o destino (com teste), guardar, migrar os antigos conferindo o hash, cair
 * no banco quando o destino falha, e o cliente continuar lendo os próprios arquivos (e só os dele).
 */
@SpringBootTest(properties = "performa.segredos.chave=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
@AutoConfigureMockMvc
class ArmazenamentoIT {

    private static final String API = "/api/v1/configuracoes/armazenamento";

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    Arquivos arquivos;

    @Autowired
    JdbcClient jdbc;

    @Test
    void trocaParaS3MigraOsAntigosEOClienteContinuaLendo() throws Exception {
        UUID empresa = UUID.randomUUID();
        UUID outra = UUID.randomUUID();
        TenantContext time = new TenantContext(UUID.randomUUID(), TipoTenant.OPERADOR, "u-time");
        String prefixo = "teste-" + UUID.randomUUID() + "/";
        byte[] antigo = "%PDF antigo".getBytes(StandardCharsets.UTF_8);

        try (S3Falso s3 = new S3Falso()) {
            // Começa no banco, como hoje.
            mvc.perform(get(API).with(operador("PERFORMA_ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.destino").value("BANCO"))
                    .andExpect(jsonPath("$.destinos[?(@.destino == 'S3')].disponivel").value(false));
            time.executar(() -> {
                arquivos.guardar(empresa, prefixo + "antigo.pdf", "Contratos/Empresa/antigo.pdf", "application/pdf", antigo);
                return null;
            });

            // Escolher S3 sem credenciais: recusa com o motivo.
            mvc.perform(put(API).with(operador("PERFORMA_ADMIN")).header("If-Match", versao())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"destino\":\"S3\"}"))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Configurações > Integrações")));

            String versaoS3 = JsonPath.read(mvc.perform(get("/api/v1/configuracoes/integracoes").with(operador("PERFORMA_ADMIN")))
                    .andReturn().getResponse().getContentAsString(), "$.integracoes[?(@.tipo == 'ARMAZENAMENTO_S3')].versao").toString()
                    .replaceAll("[\\[\\]]", "");
            mvc.perform(put("/api/v1/configuracoes/integracoes/ARMAZENAMENTO_S3").with(operador("PERFORMA_ADMIN"))
                            .header("If-Match", "\"" + versaoS3 + "\"").contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"ativa":true,"ambiente":"PRODUCAO",
                                     "parametros":{"url_endpoint":"%s","regiao":"us-east-1","bucket":"performa"},
                                     "segredos":{"access_key_id":"minio-chave","secret_access_key":"minio-segredo-1234"}}
                                    """.formatted(s3.url())))
                    .andExpect(status().isOk());

            mvc.perform(post(API + "/testar").with(operador("PERFORMA_ADMIN"))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"destino\":\"S3\"}"))
                    .andExpect(status().isNoContent());
            assertThat(s3.objetos).isEmpty(); // o arquivo de teste foi apagado

            mvc.perform(put(API).with(operador("PERFORMA_ADMIN")).header("If-Match", versao())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"destino\":\"S3\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.destino").value("S3"))
                    .andExpect(jsonPath("$.foraDoDestino").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

            // Arquivo novo vai direto para o bucket.
            byte[] novo = "%PDF novo".getBytes(StandardCharsets.UTF_8);
            time.executar(() -> {
                arquivos.guardar(empresa, prefixo + "novo.pdf", null, "application/pdf", novo);
                return null;
            });
            assertThat(s3.objetos.get("performa/" + prefixo + "novo.pdf")).isEqualTo(novo);

            // Destino fora do ar: não perde o arquivo, guarda no banco.
            s3.foraDoAr(true);
            byte[] reserva = "%PDF reserva".getBytes(StandardCharsets.UTF_8);
            time.executar(() -> {
                arquivos.guardar(empresa, prefixo + "reserva.pdf", null, "application/pdf", reserva);
                return null;
            });
            assertThat(destino(prefixo + "reserva.pdf")).isEqualTo("BANCO");
            s3.foraDoAr(false);

            // Migração leva o antigo e o reserva, conferindo o hash, e apaga do banco.
            mvc.perform(post(API + "/migracao").with(operador("PERFORMA_ADMIN")))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.emAndamento").value(true));
            Instant limite = Instant.now().plus(Duration.ofSeconds(20));
            while (JsonPath.<Boolean>read(mvc.perform(get(API).with(operador("PERFORMA_ADMIN")))
                    .andReturn().getResponse().getContentAsString(), "$.migracao.emAndamento")) {
                assertThat(Instant.now()).isBefore(limite);
                Thread.sleep(100);
            }
            mvc.perform(get(API).with(operador("PERFORMA_ADMIN")))
                    .andExpect(jsonPath("$.foraDoDestino").value(0))
                    .andExpect(jsonPath("$.migracao.falhas").value(0));
            assertThat(destino(prefixo + "antigo.pdf")).isEqualTo("S3");
            assertThat(destino(prefixo + "reserva.pdf")).isEqualTo("S3");
            assertThat(s3.objetos.get("performa/" + prefixo + "antigo.pdf")).isEqualTo(antigo);
            assertThat(time.executar(() -> jdbc.sql("select count(*) from arquivos.conteudo where chave like :p")
                    .param("p", prefixo + "%").query(Long.class).single())).isZero();

            // O cliente lê o PDF da empresa dele (as credenciais vêm como sistema) e não enxerga o de outra.
            TenantContext cliente = new TenantContext(empresa, TipoTenant.CLIENTE, "u-cliente");
            assertThat(cliente.executar(() -> arquivos.ler(prefixo + "antigo.pdf"))).contains(antigo);
            TenantContext outroCliente = new TenantContext(outra, TipoTenant.CLIENTE, "u-outro");
            assertThat(outroCliente.executar(() -> arquivos.ler(prefixo + "antigo.pdf"))).isEmpty();
        } finally {
            // Os outros testes de integração usam o mesmo banco: volta ao padrão.
            mvc.perform(put(API).with(operador("PERFORMA_ADMIN")).header("If-Match", versao())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"destino\":\"BANCO\"}"));
        }
    }

    @Test
    void soOAdministradorMudaODestino() throws Exception {
        mvc.perform(get(API).with(operador("PERFORMA_COMERCIAL"))).andExpect(status().isForbidden());
        mvc.perform(post(API + "/migracao").with(operador("PERFORMA_COMERCIAL"))).andExpect(status().isForbidden());
    }

    private String versao() throws Exception {
        return mvc.perform(get(API).with(operador("PERFORMA_ADMIN"))).andReturn().getResponse().getHeader("ETag");
    }

    private String destino(String chave) {
        return new TenantContext(UUID.randomUUID(), TipoTenant.OPERADOR, "teste").executar(() ->
                jdbc.sql("select destino from arquivos.arquivo where chave = :c").param("c", chave).query(String.class).single());
    }
}
