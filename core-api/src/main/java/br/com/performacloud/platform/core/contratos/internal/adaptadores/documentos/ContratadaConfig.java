package br.com.performacloud.platform.core.contratos.internal.adaptadores.documentos;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.performacloud.platform.core.contratos.internal.aplicacao.Contratada;

/** Dados da Performa nos contratos ({@code performa.contratada.*}, por variável de ambiente no Compose). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ContratadaConfig.Propriedades.class)
class ContratadaConfig {

    @Bean
    Contratada contratada(Propriedades p) {
        return new Contratada(p.razaoSocial(), p.documento() == null ? null : p.documento().replaceAll("\\D", ""),
                p.endereco());
    }

    @ConfigurationProperties("performa.contratada")
    record Propriedades(String razaoSocial, String documento, String endereco) {
    }
}
