package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.texto;

import java.util.Map;

import org.springframework.web.client.RestClient;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCep;

/** BrasilAPI CEP ({@code /api/cep/v1/{cep}}): último recurso, sem código IBGE (a pendência pede para confirmar o CEP). */
class BrasilApiCep implements ProvedorDeCep {

    private final RestClient http;

    BrasilApiCep(String baseUrl) {
        this.http = Http.cliente(baseUrl);
    }

    @Override
    public String nome() {
        return "BrasilAPI";
    }

    @Override
    public DadosCep consultar(String cep) {
        Map<String, Object> r = Http.buscar(http, "/{cep}", cep, "CEP");
        return new DadosCep(cep, texto(r, "street"), null, null, texto(r, "neighborhood"), texto(r, "city"), null,
                texto(r, "state"));
    }
}
