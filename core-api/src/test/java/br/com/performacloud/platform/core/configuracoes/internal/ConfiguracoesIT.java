package br.com.performacloud.platform.core.configuracoes.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.cliente;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import br.com.performacloud.platform.core.BancoDeTeste;
import br.com.performacloud.platform.core.configuracoes.ConfiguracoesDaPerforma;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.TipoTenant;

/** Dados da Performa: valor de partida do ambiente, edição pelo admin com If-Match e regras de acesso. */
@SpringBootTest(properties = {"performa.contratada.razao-social=Performa do Ambiente", "performa.contratada.documento="})
@AutoConfigureMockMvc
class ConfiguracoesIT {

    private static final String URL = "/api/v1/configuracoes/dados-da-performa";

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ConfiguracoesDaPerforma configuracoes;

    @Test
    void adminEditaOsDadosDaPerformaEOsContratosPassamAUsarOsNovos() throws Exception {
        mvc.perform(get(URL).with(operador("PERFORMA_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.razaoSocial").value("Performa do Ambiente"))
                .andExpect(jsonPath("$.salvo").value(false));

        String corpo = """
                {"razaoSocial":"Performa Cloud Serviços Ltda","nomeFantasia":"Performa Cloud",
                 "cnpj":"11.222.333/0001-81","endereco":"Rua A, 1, São Paulo/SP","email":"Contato@Performa.com.br",
                 "telefone":"(11) 4000-1234","site":"https://performacloud.com.br"}
                """;
        mvc.perform(put(URL).with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.cnpj").value("11222333000181"))
                .andExpect(jsonPath("$.email").value("contato@performa.com.br"))
                .andExpect(jsonPath("$.telefone").value("1140001234"))
                .andExpect(jsonPath("$.salvo").value(true));

        mvc.perform(put(URL).with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(corpo.replace("Rua A", "Rua B")))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""));

        // Versão velha não sobrescreve.
        mvc.perform(put(URL).with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isPreconditionFailed());

        var dados = new TenantContext(UUID.randomUUID(), TipoTenant.CLIENTE, "cliente")
                .executar(configuracoes::dadosDaPerforma);
        assertThat(dados.endereco()).startsWith("Rua B");
        assertThat(dados.cnpj()).isEqualTo("11222333000181");
    }

    @Test
    void cnpjInvalidoEhRecusado() throws Exception {
        mvc.perform(put(URL).with(operador("PERFORMA_ADMIN")).header("If-Match", "\"9\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"razaoSocial\":\"X\",\"cnpj\":\"11.222.333/0001-00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("CNPJ inválido"));
    }

    @Test
    void soAdminDoTimeAcessa() throws Exception {
        mvc.perform(get(URL).with(operador("PERFORMA_COMERCIAL"))).andExpect(status().isForbidden());
        mvc.perform(get(URL).with(cliente(UUID.randomUUID(), "CLIENTE_ADMIN"))).andExpect(status().isForbidden());
    }
}
