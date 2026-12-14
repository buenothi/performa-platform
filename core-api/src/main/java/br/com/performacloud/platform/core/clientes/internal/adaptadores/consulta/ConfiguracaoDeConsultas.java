package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais;

/**
 * Monta a consulta de CNPJ e CEP pelos provedores configurados em {@code performa.consultas.*}. Para trocar a ordem
 * ou tirar um provedor, basta a configuração (ex.: {@code PERFORMA_CONSULTAS_CNPJ=cnpja,brasilapi}); um provedor novo
 * é uma classe que implementa {@link ProvedorDeCnpj} ou {@link ProvedorDeCep} e uma linha aqui.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ConfiguracaoDeConsultas.Propriedades.class)
class ConfiguracaoDeConsultas {

    static final Map<String, String> URLS_PADRAO = Map.of(
            "brasilapi-cnpj", "https://brasilapi.com.br/api/cnpj/v1",
            "cnpja", "https://api.cnpja.com/v2/establishments",
            "receitaws", "https://receitaws.com.br/v1/cnpj",
            "viacep", "https://viacep.com.br/ws",
            "awesomeapi", "https://cep.awesomeapi.com.br",
            "brasilapi-cep", "https://brasilapi.com.br/api/cep/v1");

    @Bean
    ConsultasCadastrais consultasCadastrais(Propriedades p) {
        List<ProvedorDeCnpj> cnpj = p.cnpjOuPadrao().stream().map(n -> provedorDeCnpj(n, p)).toList();
        List<ProvedorDeCep> cep = p.cepOuPadrao().stream().map(n -> provedorDeCep(n, p)).toList();
        return new ConsultaComAlternativas(cnpj, cep, Clock.systemUTC(),
                valor(p.pausaAposFalha(), Duration.ofMinutes(1)),
                valor(p.validadeCnpj(), Duration.ofDays(1)),
                valor(p.validadeCep(), Duration.ofDays(30)));
    }

    static ProvedorDeCnpj provedorDeCnpj(String nome, Propriedades p) {
        return switch (nome.trim().toLowerCase()) {
            case "brasilapi" -> new BrasilApiCnpj(p.url("brasilapi-cnpj"));
            case "cnpja" -> new CnpjaCnpj(p.url("cnpja"));
            case "receitaws" -> new ReceitaWsCnpj(p.url("receitaws"));
            default -> throw new IllegalStateException("Provedor de CNPJ desconhecido: " + nome
                    + " (use brasilapi, cnpja ou receitaws)");
        };
    }

    static ProvedorDeCep provedorDeCep(String nome, Propriedades p) {
        return switch (nome.trim().toLowerCase()) {
            case "viacep" -> new ViaCep(p.url("viacep"));
            case "awesomeapi" -> new AwesomeApiCep(p.url("awesomeapi"));
            case "brasilapi" -> new BrasilApiCep(p.url("brasilapi-cep"));
            default -> throw new IllegalStateException("Provedor de CEP desconhecido: " + nome
                    + " (use viacep, awesomeapi ou brasilapi)");
        };
    }

    private static Duration valor(Duration d, Duration padrao) {
        return d == null ? padrao : d;
    }

    /**
     * @param cnpj           provedores de CNPJ em ordem (padrão brasilapi, cnpja, receitaws)
     * @param cep            provedores de CEP em ordem (padrão viacep, awesomeapi, brasilapi)
     * @param urls           troca a URL de um provedor (chaves de {@link #URLS_PADRAO}); útil em teste e proxy
     * @param pausaAposFalha quanto tempo um provedor que falhou fica de lado (padrão 1 min; 0 desliga)
     * @param validadeCnpj   quanto tempo a resposta de um CNPJ é reaproveitada (padrão 1 dia; 0 desliga)
     * @param validadeCep    idem para CEP (padrão 30 dias)
     */
    @ConfigurationProperties("performa.consultas")
    record Propriedades(List<String> cnpj, List<String> cep, Map<String, String> urls, Duration pausaAposFalha,
                        Duration validadeCnpj, Duration validadeCep) {

        List<String> cnpjOuPadrao() {
            return cnpj == null || cnpj.isEmpty() ? List.of("brasilapi", "cnpja", "receitaws") : cnpj;
        }

        List<String> cepOuPadrao() {
            return cep == null || cep.isEmpty() ? List.of("viacep", "awesomeapi", "brasilapi") : cep;
        }

        String url(String chave) {
            String u = urls == null ? null : urls.get(chave);
            return u == null || u.isBlank() ? URLS_PADRAO.get(chave) : u;
        }
    }
}
