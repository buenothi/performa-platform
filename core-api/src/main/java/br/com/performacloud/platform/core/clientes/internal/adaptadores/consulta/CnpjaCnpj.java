package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.digitos;
import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.objeto;
import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.texto;

import java.util.Map;

import org.springframework.web.client.RestClient;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCep;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCnpj;

/**
 * CNPJá, acesso público sem chave ({@code /v2/establishments/{cnpj}}), com o código IBGE em
 * {@code address.municipality}. Situação vem em inglês ({@code ACTIVE}...) e é traduzida para o texto da Receita.
 */
class CnpjaCnpj implements ProvedorDeCnpj {

    private final RestClient http;

    CnpjaCnpj(String baseUrl) {
        this.http = Http.cliente(baseUrl);
    }

    @Override
    public String nome() {
        return "CNPJá";
    }

    @Override
    public DadosCnpj consultar(String cnpj) {
        Map<String, Object> r = Http.buscar(http, "/{cnpj}", cnpj, "CNPJ");
        Map<String, Object> empresa = objeto(r, "company");
        Map<String, Object> endereco = objeto(r, "address");
        Object ibge = endereco.get("municipality");
        return new DadosCnpj(cnpj, texto(empresa, "legalName"), texto(r, "tradeName"),
                Portes.daReceita(texto(objeto(empresa, "size"), "code")), situacao(texto(objeto(r, "status"), "code")),
                new DadosCep(digitos(texto(endereco, "postalCode")), texto(endereco, "street"),
                        texto(endereco, "number"), texto(endereco, "details"), texto(endereco, "district"),
                        texto(endereco, "city"), ibge == null ? null : digitos(ibge.toString()),
                        texto(endereco, "state")),
                nome());
    }

    private static String situacao(String codigo) {
        if (codigo == null) {
            return null;
        }
        return switch (codigo) {
            case "ACTIVE" -> "ATIVA";
            case "SUSPENDED" -> "SUSPENSA";
            case "NONCOMPLIANT" -> "INAPTA";
            case "CLOSED" -> "BAIXADA";
            case "VOID" -> "NULA";
            default -> codigo;
        };
    }
}
