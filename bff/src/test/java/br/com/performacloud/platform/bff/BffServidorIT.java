package br.com.performacloud.platform.bff;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

/**
 * Testes com o servidor de verdade (Tomcat), porque o MockMvc não faz o encaminhamento para {@code /error}
 * que o contêiner faz depois de um {@code sendError}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"BFF_CLIENT_SECRET=segredo-de-teste", "WEB_URL=http://127.0.0.1:1"})
@Import(BffSegurancaIT.Redis.class)
class BffServidorIT {

    @LocalServerPort
    int porta;

    private RestClient cliente() {
        return RestClient.builder().baseUrl("http://localhost:" + porta).build();
    }

    @Test
    void escritaSemCsrfEhRecusadaComoErroDoBffENaoComoPaginaDoSpa() {
        ResponseEntity<String> resposta = cliente().post().uri("/api/v1/empresas")
                .contentType(MediaType.APPLICATION_JSON).body("{}")
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> { })
                .toEntity(String.class);

        assertThat(resposta.getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void paginaDeAcessoNegadoEhServidaPeloProprioBff() {
        ResponseEntity<byte[]> resposta = cliente().get().uri("/acesso-negado.html")
                .retrieve().toEntity(byte[].class);

        assertThat(resposta.getStatusCode().value()).isEqualTo(200);
        assertThat(new String(resposta.getBody(), StandardCharsets.UTF_8)).contains("Este acesso não é por aqui");
    }
}
