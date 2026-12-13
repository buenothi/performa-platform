package br.com.performacloud.platform.core.telefonia.internal;

import static br.com.performacloud.platform.core.TokensDeTeste.TENANT_PERFORMA;
import static br.com.performacloud.platform.core.TokensDeTeste.operador;
import static br.com.performacloud.platform.core.TokensDeTeste.token;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import br.com.performacloud.platform.core.shared.TipoTenant;

/** Ramal com senha cifrada: o administrador grava, a senha só volta para o dono do ramal, pela linha do softphone. */
@SpringBootTest(properties = "performa.segredos.chave=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
@AutoConfigureMockMvc
class TelefoniaIT {

    private static final String API = "/api/v1/telefonia";

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registry) {
        BancoDeTeste.registrar(registry);
    }

    @Autowired
    MockMvc mvc;

    @Test
    void ramalDoTimeRegistraNaCentral() throws Exception {
        String pessoa = "pessoa-" + UUID.randomUUID();
        String numero = String.valueOf(3000 + (int) (Math.random() * 6000));

        // Sem central e sem ramal, o softphone fica desligado.
        mvc.perform(get(API + "/minha-linha").with(token(TENANT_PERFORMA, TipoTenant.OPERADOR, "PERFORMA_COMERCIAL", pessoa)))
                .andExpect(status().isConflict());

        mvc.perform(put("/api/v1/configuracoes/integracoes/PABX").with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"ativa":true,"ambiente":"PRODUCAO","parametros":{"servidor_wss":"https://pabx.exemplo.com.br/ws",
                                 "dominio_sip":"pabx.exemplo.com.br"}}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("wss://")));
        mvc.perform(put("/api/v1/configuracoes/integracoes/PABX").with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"ativa":true,"ambiente":"PRODUCAO","parametros":{"servidor_wss":"wss://pabx.exemplo.com.br:8089/ws",
                                 "dominio_sip":"pabx.exemplo.com.br","prefixo_externo":"0","servidores_ice":"stun:stun.l.google.com:19302 turn:turn.exemplo.com.br:3478",
                                 "turn_usuario":"performa"},"segredos":{"turn_senha":"senha-do-turn"}}"""))
                .andExpect(status().isOk());

        // Ativar sem senha não pode; com senha, a resposta não traz a senha.
        mvc.perform(put(API + "/ramais/" + pessoa).with(operador("PERFORMA_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numero\":\"" + numero + "\",\"ativo\":true}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(API + "/ramais/" + pessoa).with(operador("PERFORMA_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numero\":\"" + numero + "\",\"nomeExibicao\":\"Ana Comercial\",\"ativo\":true,\"senha\":\"S3nha-do-ramal\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(content().string(not(containsString("S3nha"))))
                .andExpect(jsonPath("$.usuarioSip").value(numero))
                .andExpect(jsonPath("$.temSenha").value(true));

        mvc.perform(get(API + "/ramais").with(operador("PERFORMA_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.centralLigada").value(true))
                .andExpect(content().string(not(containsString("S3nha"))));

        // Outra pessoa não pode pegar o mesmo número.
        mvc.perform(put(API + "/ramais/outra-" + pessoa).with(operador("PERFORMA_ADMIN")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numero\":\"" + numero + "\",\"ativo\":false}"))
                .andExpect(status().isConflict());

        // O dono recebe a linha completa, sem cache.
        mvc.perform(get(API + "/minha-linha").with(token(TENANT_PERFORMA, TipoTenant.OPERADOR, "PERFORMA_COMERCIAL", pessoa)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.servidorWss").value("wss://pabx.exemplo.com.br:8089/ws"))
                .andExpect(jsonPath("$.ramal").value(numero))
                .andExpect(jsonPath("$.prefixoExterno").value("0"))
                .andExpect(jsonPath("$.senha").value("S3nha-do-ramal"))
                .andExpect(jsonPath("$.servidoresIce[1].urls").value("turn:turn.exemplo.com.br:3478"))
                .andExpect(jsonPath("$.servidoresIce[1].credential").value("senha-do-turn"));

        // Alterar sem mandar a senha mantém a gravada; versão errada é recusada.
        mvc.perform(put(API + "/ramais/" + pessoa).with(operador("PERFORMA_ADMIN")).header("If-Match", "\"7\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"numero\":\"" + numero + "\",\"ativo\":true}"))
                .andExpect(status().isPreconditionFailed());
        mvc.perform(put(API + "/ramais/" + pessoa).with(operador("PERFORMA_ADMIN")).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"numero\":\"" + numero + "\",\"ativo\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get(API + "/minha-linha").with(token(TENANT_PERFORMA, TipoTenant.OPERADOR, "PERFORMA_COMERCIAL", pessoa)))
                .andExpect(jsonPath("$.senha").value("S3nha-do-ramal"));

        mvc.perform(delete(API + "/ramais/" + pessoa).with(operador("PERFORMA_ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(get(API + "/minha-linha").with(token(TENANT_PERFORMA, TipoTenant.OPERADOR, "PERFORMA_COMERCIAL", pessoa)))
                .andExpect(status().isConflict());
    }

    @Test
    void soAdminCuidaDosRamaisEClienteNaoTemSoftphone() throws Exception {
        mvc.perform(get(API + "/ramais").with(operador("PERFORMA_COMERCIAL"))).andExpect(status().isForbidden());
        mvc.perform(put(API + "/ramais/x").with(operador("PERFORMA_TECNICO")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"numero\":\"2001\"}")).andExpect(status().isForbidden());
        mvc.perform(get(API + "/minha-linha").with(token(UUID.randomUUID(), TipoTenant.CLIENTE, "CLIENTE_ADMIN", "c1")))
                .andExpect(status().isForbidden());
    }
}
