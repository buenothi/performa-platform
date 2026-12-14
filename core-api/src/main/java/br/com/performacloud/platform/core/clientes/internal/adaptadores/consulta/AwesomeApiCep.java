package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.texto;

import java.util.Map;

import org.springframework.web.client.RestClient;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCep;

/** AwesomeAPI CEP ({@code /json/{cep}}): também traz o código IBGE ({@code city_ibge}). */
class AwesomeApiCep implements ProvedorDeCep {

    private final RestClient http;

    AwesomeApiCep(String baseUrl) {
        this.http = Http.cliente(baseUrl);
    }

    @Override
    public String nome() {
        return "AwesomeAPI";
    }

    @Override
    public DadosCep consultar(String cep) {
        Map<String, Object> r = Http.buscar(http, "/json/{cep}", cep, "CEP");
        return new DadosCep(cep, texto(r, "address"), null, null, texto(r, "district"), texto(r, "city"),
                Http.digitos(texto(r, "city_ibge")), texto(r, "state"));
    }
}
