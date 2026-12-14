package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.ConsultaException;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCep;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCnpj;
import br.com.performacloud.platform.core.clientes.internal.dominio.Porte;

/**
 * Consulta de CNPJ e CEP contra um servidor falso que imita cada provedor (BrasilAPI, CNPJá, ReceitaWS, ViaCEP,
 * AwesomeAPI): leitura de cada formato, alternativa quando um cai, pausa, cache e código IBGE completado pelo CEP.
 */
class ConsultaComAlternativasTest {

    private static final String CNPJ = "11222333000181";
    private static final String CNPJ_INEXISTENTE = "44555666000181";

    private HttpServer servidor;
    private String base;
    /** Status forçado por caminho (ex.: 503 para simular provedor fora do ar). */
    private final Map<String, Integer> forcar = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> chamadas = new ConcurrentHashMap<>();
    private Instant agora = Instant.parse("2026-12-13T12:00:00Z");

    @BeforeEach
    void subir() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        rota("/brasilapi/cnpj/" + CNPJ, 200, """
                {"cnpj":"11222333000181","razao_social":"EXEMPLO ADVOGADOS","nome_fantasia":"",
                 "porte":"EMPRESA DE PEQUENO PORTE","opcao_pelo_mei":false,
                 "descricao_situacao_cadastral":"ATIVA","descricao_tipo_de_logradouro":"AVENIDA",
                 "logradouro":"PAULISTA","numero":"1000","complemento":"CONJ 51","bairro":"BELA VISTA",
                 "municipio":"SAO PAULO","uf":"SP","cep":"01310100","codigo_municipio_ibge":3550308}""");
        rota("/brasilapi/cnpj/" + CNPJ_INEXISTENTE, 404, "{\"message\":\"CNPJ não encontrado\"}");
        rota("/cnpja/" + CNPJ, 200, """
                {"taxId":"11222333000181","tradeName":"Exemplo","company":{"legalName":"EXEMPLO ADVOGADOS",
                 "size":{"code":"MICRO","label":"Microempresa"}},"status":{"code":"SUSPENDED","label":"Suspensa"},
                 "address":{"municipality":3550308,"street":"Avenida Paulista","number":"1000","details":"Conj 51",
                 "district":"Bela Vista","city":"São Paulo","state":"SP","postalCode":"01310100"}}""");
        rota("/cnpja/" + CNPJ_INEXISTENTE, 404, "{\"code\":404}");
        rota("/receitaws/" + CNPJ, 200, """
                {"status":"OK","nome":"EXEMPLO ADVOGADOS","fantasia":"EXEMPLO","porte":"MICRO EMPRESA",
                 "situacao":"ATIVA","logradouro":"AV PAULISTA","numero":"1000","complemento":"","bairro":"BELA VISTA",
                 "municipio":"SAO PAULO","uf":"SP","cep":"01.310-100","simei":{"optante":true}}""");
        rota("/receitaws/" + CNPJ_INEXISTENTE, 200,
                "{\"status\":\"ERROR\",\"message\":\"CNPJ rejeitado pela Receita Federal\"}");
        rota("/viacep/01310100/json/", 200, """
                {"cep":"01310-100","logradouro":"Avenida Paulista","complemento":"de 612 a 1510 - lado par",
                 "bairro":"Bela Vista","localidade":"São Paulo","uf":"SP","ibge":"3550308"}""");
        rota("/viacep/99999999/json/", 200, "{\"erro\": \"true\"}");
        rota("/awesome/json/01310100", 200, """
                {"cep":"01310100","address":"Avenida Paulista","district":"Bela Vista","city":"São Paulo",
                 "state":"SP","city_ibge":"3550308"}""");
        rota("/awesome/json/99999999", 404, "{\"code\":\"not_found\"}");
        rota("/brasilapi/cep/01310100", 200, """
                {"cep":"01310100","state":"SP","city":"São Paulo","neighborhood":"Bela Vista",
                 "street":"Avenida Paulista"}""");
        servidor.start();
        base = "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    @AfterEach
    void descer() {
        servidor.stop(0);
    }

    // --- leitura de cada provedor ---

    @Test
    void brasilApiPreencheDadosDoCnpj() {
        DadosCnpj d = consulta(List.of("brasilapi"), List.of("viacep")).consultarCnpj("11.222.333/0001-81");
        assertThat(d.razaoSocial()).isEqualTo("EXEMPLO ADVOGADOS");
        assertThat(d.nomeFantasia()).isNull();
        assertThat(d.porte()).isEqualTo(Porte.EPP);
        assertThat(d.situacaoCadastral()).isEqualTo("ATIVA");
        assertThat(d.endereco().logradouro()).isEqualTo("AVENIDA PAULISTA");
        assertThat(d.endereco().codigoIbge()).isEqualTo("3550308");
        assertThat(d.endereco().cep()).isEqualTo("01310100");
        assertThat(d.fonte()).isEqualTo("BrasilAPI");
    }

    @Test
    void cnpjaTraduzSituacaoEPorte() {
        DadosCnpj d = consulta(List.of("cnpja"), List.of("viacep")).consultarCnpj(CNPJ);
        assertThat(d.razaoSocial()).isEqualTo("EXEMPLO ADVOGADOS");
        assertThat(d.nomeFantasia()).isEqualTo("Exemplo");
        assertThat(d.porte()).isEqualTo(Porte.ME);
        assertThat(d.situacaoCadastral()).isEqualTo("SUSPENSA");
        assertThat(d.endereco().complemento()).isEqualTo("Conj 51");
        assertThat(d.endereco().codigoIbge()).isEqualTo("3550308");
        assertThat(d.fonte()).isEqualTo("CNPJá");
    }

    @Test
    void receitaWsCompletaCodigoIbgePeloCep() {
        DadosCnpj d = consulta(List.of("receitaws"), List.of("viacep")).consultarCnpj(CNPJ);
        assertThat(d.porte()).isEqualTo(Porte.MEI);
        assertThat(d.endereco().cep()).isEqualTo("01310100");
        assertThat(d.endereco().complemento()).isNull();
        assertThat(d.endereco().codigoIbge()).isEqualTo("3550308");
        assertThat(d.fonte()).isEqualTo("ReceitaWS");
    }

    @Test
    void viaCepPreencheEndereco() {
        DadosCep d = consulta(List.of("brasilapi"), List.of("viacep")).consultarCep("01310-100");
        assertThat(d.municipio()).isEqualTo("São Paulo");
        assertThat(d.codigoIbge()).isEqualTo("3550308");
        assertThat(d.numero()).isNull();
    }

    @Test
    void awesomeApiPreencheEndereco() {
        DadosCep d = consulta(List.of("brasilapi"), List.of("awesomeapi")).consultarCep("01310100");
        assertThat(d.logradouro()).isEqualTo("Avenida Paulista");
        assertThat(d.codigoIbge()).isEqualTo("3550308");
    }

    // --- regras da orquestração ---

    @Test
    void provedorForaDoArPassaParaOProximoEFicaEmPausa() {
        forcar.put("/brasilapi/cnpj/" + CNPJ, 503);
        var c = consulta(List.of("brasilapi", "cnpja"), List.of("viacep"), Duration.ofMinutes(1), Duration.ZERO);

        assertThat(c.consultarCnpj(CNPJ).fonte()).isEqualTo("CNPJá");
        assertThat(c.consultarCnpj(CNPJ).fonte()).isEqualTo("CNPJá");
        assertThat(chamadas("/brasilapi/cnpj/" + CNPJ)).as("em pausa, não é chamado de novo").isEqualTo(1);

        agora = agora.plus(Duration.ofMinutes(2));
        forcar.clear();
        assertThat(c.consultarCnpj(CNPJ).fonte()).as("passada a pausa, volta a ser o primeiro").isEqualTo("BrasilAPI");
    }

    @Test
    void cepSemCodigoIbgeTentaOutroProvedor() {
        DadosCep d = consulta(List.of("brasilapi"), List.of("brasilapi", "awesomeapi")).consultarCep("01310100");
        assertThat(d.codigoIbge()).isEqualTo("3550308");
        assertThat(d.bairro()).isEqualTo("Bela Vista");
    }

    @Test
    void cepSemCodigoIbgeEmNenhumProvedorAindaDevolveOEndereco() {
        DadosCep d = consulta(List.of("brasilapi"), List.of("brasilapi")).consultarCep("01310100");
        assertThat(d.logradouro()).isEqualTo("Avenida Paulista");
        assertThat(d.codigoIbge()).isNull();
    }

    @Test
    void respostaFicaGuardadaAteVencer() {
        var c = consulta(List.of("brasilapi"), List.of("viacep"), Duration.ZERO, Duration.ofDays(1));
        c.consultarCnpj(CNPJ);
        c.consultarCnpj(CNPJ);
        assertThat(chamadas("/brasilapi/cnpj/" + CNPJ)).isEqualTo(1);
        agora = agora.plus(Duration.ofDays(2));
        c.consultarCnpj(CNPJ);
        assertThat(chamadas("/brasilapi/cnpj/" + CNPJ)).isEqualTo(2);
    }

    @Test
    void cnpjInexistenteViraNaoEncontrado() {
        assertThatThrownBy(() -> consulta(List.of("brasilapi", "cnpja", "receitaws"), List.of("viacep"))
                .consultarCnpj(CNPJ_INEXISTENTE))
                .isInstanceOfSatisfying(ConsultaException.class, e -> assertThat(e.naoEncontrado()).isTrue());
    }

    @Test
    void naoEncontradoEmUmEFalhaNoOutroAindaENaoEncontrado() {
        forcar.put("/cnpja/" + CNPJ_INEXISTENTE, 500);
        assertThatThrownBy(() -> consulta(List.of("brasilapi", "cnpja"), List.of("viacep"))
                .consultarCnpj(CNPJ_INEXISTENTE))
                .isInstanceOfSatisfying(ConsultaException.class, e -> assertThat(e.naoEncontrado()).isTrue());
    }

    @Test
    void cepInexistenteViraNaoEncontrado() {
        assertThatThrownBy(() -> consulta(List.of("brasilapi"), List.of("viacep", "awesomeapi"))
                .consultarCep("99999-999"))
                .isInstanceOfSatisfying(ConsultaException.class, e -> assertThat(e.naoEncontrado()).isTrue());
    }

    @Test
    void todosForaDoArViraIndisponivel() {
        forcar.put("/viacep/01310100/json/", 500);
        forcar.put("/awesome/json/01310100", 429);
        assertThatThrownBy(() -> consulta(List.of("brasilapi"), List.of("viacep", "awesomeapi"))
                .consultarCep("01310100"))
                .isInstanceOfSatisfying(ConsultaException.class, e -> assertThat(e.naoEncontrado()).isFalse());
    }

    @Test
    void cpfNaoEConsultado() {
        assertThatThrownBy(() -> consulta(List.of("brasilapi"), List.of("viacep")).consultarCnpj("52998224725"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void provedorDesconhecidoNaConfiguracaoFalhaNaSubida() {
        assertThatThrownBy(() -> consulta(List.of("serpro"), List.of("viacep")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("serpro");
    }

    // --- apoio ---

    private ConsultaComAlternativas consulta(List<String> cnpj, List<String> cep) {
        return consulta(cnpj, cep, Duration.ZERO, Duration.ZERO);
    }

    private ConsultaComAlternativas consulta(List<String> cnpj, List<String> cep, Duration pausa, Duration validade) {
        var p = new ConfiguracaoDeConsultas.Propriedades(cnpj, cep, Map.of(
                "brasilapi-cnpj", base + "/brasilapi/cnpj",
                "cnpja", base + "/cnpja",
                "receitaws", base + "/receitaws",
                "viacep", base + "/viacep",
                "awesomeapi", base + "/awesome",
                "brasilapi-cep", base + "/brasilapi/cep"), null, null, null);
        Clock relogio = new Clock() {
            @Override
            public Instant instant() {
                return agora;
            }

            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }
        };
        return new ConsultaComAlternativas(
                cnpj.stream().map(n -> ConfiguracaoDeConsultas.provedorDeCnpj(n, p)).toList(),
                cep.stream().map(n -> ConfiguracaoDeConsultas.provedorDeCep(n, p)).toList(),
                relogio, pausa, validade, validade);
    }

    private int chamadas(String caminho) {
        AtomicInteger n = chamadas.get(caminho);
        return n == null ? 0 : n.get();
    }

    private void rota(String caminho, int status, String corpo) {
        servidor.createContext(caminho, t -> {
            chamadas.computeIfAbsent(caminho, k -> new AtomicInteger()).incrementAndGet();
            responder(t, forcar.getOrDefault(caminho, status), corpo);
        });
    }

    private static void responder(HttpExchange t, int status, String corpo) throws IOException {
        byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
        t.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        t.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = t.getResponseBody()) {
            os.write(bytes);
        }
    }
}
