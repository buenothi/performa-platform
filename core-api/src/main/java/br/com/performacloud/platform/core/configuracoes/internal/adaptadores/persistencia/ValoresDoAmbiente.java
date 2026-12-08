package br.com.performacloud.platform.core.configuracoes.internal.adaptadores.persistencia;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import br.com.performacloud.platform.core.configuracoes.internal.dominio.PerfilDaPerforma;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.ValoresIniciais;

/**
 * Valores de partida dos dados da Performa ({@code performa.contratada.*}, por variável de ambiente no Compose).
 * Valem até alguém salvar em Configurações; depois disso o banco manda.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ValoresDoAmbiente.Propriedades.class)
class ValoresDoAmbiente implements ValoresIniciais {

    private final Propriedades p;

    ValoresDoAmbiente(Propriedades p) {
        this.p = p;
    }

    @Override
    public PerfilDaPerforma.Dados dadosDaPerforma() {
        return new PerfilDaPerforma.Dados(p.razaoSocial(), null, p.documento(), p.endereco(), null, null, null);
    }

    @ConfigurationProperties("performa.contratada")
    record Propriedades(String razaoSocial, String documento, String endereco) {
    }
}
