package br.com.performacloud.platform.core.clientes.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.sun.net.httpserver.HttpServer;

/** Consulta de CNPJ e CEP contra um servidor falso que imita a BrasilAPI e o ViaCEP. */
class ConsultaPublicaTest {

    private HttpServer servidor;
    private ConsultaPublica consulta;

    @BeforeEach
    void subir() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/cnpj/11222333000181", t -> responder(t, 200, """
                {"cnpj":"11222333000181","razao_social":"EXEMPLO ADVOGADOS","nome_fantasia":"",
                 "porte":"EMPRESA DE PEQUENO PORTE","opcao_pelo_mei":false,
                 "descricao_situacao_cadastral":"ATIVA","descricao_tipo_de_logradouro":"AVENIDA",
                 "logradouro":"PAULISTA","numero":"1000","complemento":"CONJ 51","bairro":"BELA VISTA",
                 "municipio":"SAO PAULO","uf":"SP","cep":"01310100","codigo_municipio_ibge":3550308}"""));
        servidor.createContext("/cnpj/44555666000181", t -> responder(t, 404, "{\"message\":\"CNPJ não encontrado\"}"));
        servidor.createContext("/cep/01310100/json/", t -> responder(t, 200, """
                {"cep":"01310-100","logradouro":"Avenida Paulista","complemento":"de 612 a 1510 - lado par",
                 "bairro":"Bela Vista","localidade":"São Paulo","uf":"SP","ibge":"3550308"}"""));
        servidor.createContext("/cep/99999999/json/", t -> responder(t, 200, "{\"erro\": \"true\"}"));
        servidor.start();
        String base = "http://127.0.0.1:" + servidor.getAddress().getPort();
        consulta = new ConsultaPublica(base + "/cnpj", base + "/cep");
    }

    @AfterEach
    void descer() {
        servidor.stop(0);
    }

    @Test
    void preencheDadosDoCnpj() {
        ConsultaPublica.DadosCnpj d = consulta.consultarCnpj("11.222.333/0001-81");
        assertThat(d.razaoSocial()).isEqualTo("EXEMPLO ADVOGADOS");
        assertThat(d.nomeFantasia()).isNull();
        assertThat(d.porte()).isEqualTo(Porte.EPP);
        assertThat(d.situacaoCadastral()).isEqualTo("ATIVA");
        assertThat(d.endereco().logradouro()).isEqualTo("AVENIDA PAULISTA");
        assertThat(d.endereco().codigoIbge()).isEqualTo("3550308");
        assertThat(d.endereco().cep()).isEqualTo("01310100");
    }

    @Test
    void cnpjInexistenteViraNaoEncontrado() {
        assertThatThrownBy(() -> consulta.consultarCnpj("44555666000181"))
                .isInstanceOfSatisfying(ConsultaPublica.ConsultaException.class,
                        e -> assertThat(e.status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void cpfNaoEConsultado() {
        assertThatThrownBy(() -> consulta.consultarCnpj("52998224725")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void preencheEnderecoPeloCep() {
        ConsultaPublica.DadosCep d = consulta.consultarCep("01310-100");
        assertThat(d.municipio()).isEqualTo("São Paulo");
        assertThat(d.codigoIbge()).isEqualTo("3550308");
        assertThat(d.numero()).isNull();
    }

    @Test
    void cepInexistenteViraNaoEncontrado() {
        assertThatThrownBy(() -> consulta.consultarCep("99999-999"))
                .isInstanceOfSatisfying(ConsultaPublica.ConsultaException.class,
                        e -> assertThat(e.status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void servicoForaDoArViraIndisponivel() {
        ConsultaPublica fora = new ConsultaPublica("http://127.0.0.1:1/cnpj", "http://127.0.0.1:1/cep");
        assertThatThrownBy(() -> fora.consultarCep("01310100"))
                .isInstanceOfSatisfying(ConsultaPublica.ConsultaException.class,
                        e -> assertThat(e.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    private static void responder(com.sun.net.httpserver.HttpExchange t, int status, String corpo) throws IOException {
        byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
        t.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        t.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = t.getResponseBody()) {
            os.write(bytes);
        }
    }
}
