package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.digitos;
import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.texto;

import java.util.Map;

import org.springframework.web.client.RestClient;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCep;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCnpj;
import br.com.performacloud.platform.core.clientes.internal.dominio.Porte;

/** BrasilAPI ({@code /api/cnpj/v1/{cnpj}}): dados abertos da Receita, com o código IBGE do município. */
class BrasilApiCnpj implements ProvedorDeCnpj {

    private final RestClient http;

    BrasilApiCnpj(String baseUrl) {
        this.http = Http.cliente(baseUrl);
    }

    @Override
    public String nome() {
        return "BrasilAPI";
    }

    @Override
    public DadosCnpj consultar(String cnpj) {
        Map<String, Object> r = Http.buscar(http, "/{cnpj}", cnpj, "CNPJ");
        String tipoLogradouro = texto(r, "descricao_tipo_de_logradouro");
        String logradouro = texto(r, "logradouro");
        if (tipoLogradouro != null && logradouro != null
                && !logradouro.toUpperCase().startsWith(tipoLogradouro.toUpperCase())) {
            logradouro = tipoLogradouro + " " + logradouro;
        }
        Object ibge = r.get("codigo_municipio_ibge");
        return new DadosCnpj(cnpj, texto(r, "razao_social"), texto(r, "nome_fantasia"), porte(r),
                texto(r, "descricao_situacao_cadastral"),
                new DadosCep(digitos(texto(r, "cep")), logradouro, texto(r, "numero"), texto(r, "complemento"),
                        texto(r, "bairro"), texto(r, "municipio"), ibge == null ? null : digitos(ibge.toString()),
                        texto(r, "uf")),
                nome());
    }

    private static Porte porte(Map<String, Object> r) {
        if (Boolean.TRUE.equals(r.get("opcao_pelo_mei"))) {
            return Porte.MEI;
        }
        return Portes.daReceita(texto(r, "porte"));
    }
}
