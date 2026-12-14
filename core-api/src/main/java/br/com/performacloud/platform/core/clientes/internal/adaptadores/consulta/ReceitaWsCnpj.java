package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.digitos;
import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.objeto;
import static br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta.Http.texto;

import java.util.Map;

import org.springframework.web.client.RestClient;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.ConsultaException;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCep;
import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.DadosCnpj;
import br.com.performacloud.platform.core.clientes.internal.dominio.Porte;

/**
 * ReceitaWS gratuita ({@code /v1/cnpj/{cnpj}}), poucas consultas por minuto. Não traz o código IBGE: quem
 * orquestra completa pelo CEP. Erro vem com HTTP 200 e {@code "status": "ERROR"}.
 */
class ReceitaWsCnpj implements ProvedorDeCnpj {

    private final RestClient http;

    ReceitaWsCnpj(String baseUrl) {
        this.http = Http.cliente(baseUrl);
    }

    @Override
    public String nome() {
        return "ReceitaWS";
    }

    @Override
    public DadosCnpj consultar(String cnpj) {
        Map<String, Object> r = Http.buscar(http, "/{cnpj}", cnpj, "CNPJ");
        if ("ERROR".equalsIgnoreCase(texto(r, "status"))) {
            String msg = String.valueOf(texto(r, "message")).toLowerCase();
            // "CNPJ inválido" / "CNPJ rejeitado pela Receita" = não existe; o resto (limite, instabilidade) = falha.
            boolean naoExiste = msg.contains("inválido") || msg.contains("invalido") || msg.contains("rejeitado");
            throw new ConsultaException(naoExiste, naoExiste ? "CNPJ não encontrado" : "A consulta de CNPJ não respondeu agora.");
        }
        Porte porte = Boolean.TRUE.equals(objeto(r, "simei").get("optante")) ? Porte.MEI : Portes.daReceita(texto(r, "porte"));
        return new DadosCnpj(cnpj, texto(r, "nome"), texto(r, "fantasia"), porte, texto(r, "situacao"),
                new DadosCep(digitos(texto(r, "cep")), texto(r, "logradouro"), texto(r, "numero"),
                        texto(r, "complemento"), texto(r, "bairro"), texto(r, "municipio"), null, texto(r, "uf")),
                nome());
    }
}
