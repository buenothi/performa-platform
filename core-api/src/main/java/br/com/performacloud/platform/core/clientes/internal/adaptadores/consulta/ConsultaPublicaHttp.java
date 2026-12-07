package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import java.time.Duration;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais;
import br.com.performacloud.platform.core.clientes.internal.dominio.Documento;
import br.com.performacloud.platform.core.clientes.internal.dominio.Porte;
import br.com.performacloud.platform.core.clientes.internal.dominio.TipoPessoa;

/**
 * Adaptador HTTP da porta {@link ConsultasCadastrais}: CNPJ na BrasilAPI (dados da Receita) e CEP no ViaCEP
 * (traz o código IBGE do município, exigido pela NFS-e). As URLs são configuráveis para testes e para trocar de
 * provedor sem mudar código.
 */
@Component
class ConsultaPublicaHttp implements ConsultasCadastrais {

    private static final ParameterizedTypeReference<Map<String, Object>> MAPA = new ParameterizedTypeReference<>() {
    };

    private final RestClient cnpj;
    private final RestClient cep;

    ConsultaPublicaHttp(@Value("${performa.consultas.cnpj-url:https://brasilapi.com.br/api/cnpj/v1}") String cnpjUrl,
                    @Value("${performa.consultas.cep-url:https://viacep.com.br/ws}") String cepUrl) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(3));
        fabrica.setReadTimeout(Duration.ofSeconds(8));
        this.cnpj = RestClient.builder().baseUrl(cnpjUrl).requestFactory(fabrica).build();
        this.cep = RestClient.builder().baseUrl(cepUrl).requestFactory(fabrica).build();
    }

    @Override
    public DadosCnpj consultarCnpj(String cnpjInformado) {
        Documento documento = new Documento(cnpjInformado);
        if (documento.tipo() != TipoPessoa.PJ) {
            throw new IllegalArgumentException("Informe um CNPJ");
        }
        Map<String, Object> r = buscar(cnpj, "/{cnpj}", documento.numero(), "CNPJ");
        String tipoLogradouro = texto(r, "descricao_tipo_de_logradouro");
        String logradouro = texto(r, "logradouro");
        if (tipoLogradouro != null && logradouro != null
                && !logradouro.toUpperCase().startsWith(tipoLogradouro.toUpperCase())) {
            logradouro = tipoLogradouro + " " + logradouro;
        }
        Object ibge = r.get("codigo_municipio_ibge");
        return new DadosCnpj(documento.numero(), texto(r, "razao_social"), texto(r, "nome_fantasia"),
                porte(r), texto(r, "descricao_situacao_cadastral"),
                new DadosCep(digitos(texto(r, "cep")), logradouro, texto(r, "numero"), texto(r, "complemento"),
                        texto(r, "bairro"), texto(r, "municipio"), ibge == null ? null : digitos(ibge.toString()),
                        texto(r, "uf")));
    }

    @Override
    public DadosCep consultarCep(String cepInformado) {
        String digitos = digitos(cepInformado);
        if (digitos.length() != 8) {
            throw new IllegalArgumentException("CEP deve ter 8 dígitos");
        }
        Map<String, Object> r = buscar(cep, "/{cep}/json/", digitos, "CEP");
        if (Boolean.TRUE.equals(r.get("erro")) || "true".equals(String.valueOf(r.get("erro")))) {
            throw new ConsultaException(true, "CEP não encontrado");
        }
        return new DadosCep(digitos, texto(r, "logradouro"), null, texto(r, "complemento"), texto(r, "bairro"),
                texto(r, "localidade"), texto(r, "ibge"), texto(r, "uf"));
    }

    private static Map<String, Object> buscar(RestClient cliente, String caminho, String valor, String oQue) {
        try {
            Map<String, Object> r = cliente.get().uri(caminho, valor).retrieve().body(MAPA);
            if (r == null) {
                throw new ConsultaException(true, oQue + " não encontrado");
            }
            return r;
        } catch (HttpClientErrorException.NotFound | HttpClientErrorException.BadRequest e) {
            throw new ConsultaException(true, oQue + " não encontrado");
        } catch (RestClientException e) {
            throw new ConsultaException(false,
                    "A consulta de " + oQue + " não respondeu agora. Preencha os dados à mão.");
        }
    }

    private static Porte porte(Map<String, Object> r) {
        if (Boolean.TRUE.equals(r.get("opcao_pelo_mei"))) {
            return Porte.MEI;
        }
        String porte = texto(r, "porte");
        if (porte == null) {
            return null;
        }
        return switch (porte.toUpperCase()) {
            case "MICRO EMPRESA", "ME" -> Porte.ME;
            case "EMPRESA DE PEQUENO PORTE", "EPP" -> Porte.EPP;
            default -> null; // "DEMAIS": a Receita não distingue médio de grande.
        };
    }

    private static String texto(Map<String, Object> r, String chave) {
        Object v = r.get(chave);
        if (v == null) {
            return null;
        }
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static String digitos(String s) {
        return s == null ? null : s.replaceAll("\\D", "");
    }
}
