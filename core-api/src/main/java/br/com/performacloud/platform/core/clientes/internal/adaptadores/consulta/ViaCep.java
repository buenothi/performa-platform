package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.texto;

import java.util.Map;

import org.springframework.web.client.RestClient;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.ConsultaException;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCep;

/** ViaCEP ({@code /ws/{cep}/json/}): traz o código IBGE do município, exigido pela NFS-e. */
class ViaCep implements ProvedorDeCep {

    private final RestClient http;

    ViaCep(String baseUrl) {
        this.http = Http.cliente(baseUrl);
    }

    @Override
    public String nome() {
        return "ViaCEP";
    }

    @Override
    public DadosCep consultar(String cep) {
        Map<String, Object> r = Http.buscar(http, "/{cep}/json/", cep, "CEP");
        if ("true".equals(String.valueOf(r.get("erro")))) {
            throw new ConsultaException(true, "CEP não encontrado");
        }
        return new DadosCep(cep, texto(r, "logradouro"), null, texto(r, "complemento"), texto(r, "bairro"),
                texto(r, "localidade"), Http.digitos(texto(r, "ibge")), texto(r, "uf"));
    }
}
