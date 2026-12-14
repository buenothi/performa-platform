package br.com.performacloud.platform.core.notificacoes.internal.adaptadores.canais;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import br.com.performacloud.platform.core.notificacoes.internal.dominio.Mensagem;

class FormatosDosCanaisTest {

    private final Mensagem m = new Mensagem("Contrato 2026/0007 aceito", "Silva & Moraes <SP> aceitou.\nEntra em vigor dia 1º.",
            "https://manager.performacloud.com.br/contratos/1");

    @Test
    void slackEscapaEMontaLink() {
        assertThat(MensageiroHttp.slack(m)).isEqualTo("""
                *Contrato 2026/0007 aceito*
                Silva &amp; Moraes &lt;SP&gt; aceitou.
                Entra em vigor dia 1º.
                <https://manager.performacloud.com.br/contratos/1|Abrir no Service Manager>""");
    }

    @Test
    @SuppressWarnings("unchecked")
    void teamsMandaAdaptiveCardComBotao() {
        Map<String, Object> corpo = MensageiroHttp.teams(m);
        Map<String, Object> anexo = ((List<Map<String, Object>>) corpo.get("attachments")).get(0);
        assertThat(anexo.get("contentType")).isEqualTo("application/vnd.microsoft.card.adaptive");
        Map<String, Object> cartao = (Map<String, Object>) anexo.get("content");
        assertThat(cartao.get("type")).isEqualTo("AdaptiveCard");
        assertThat((List<?>) cartao.get("body")).hasSize(2);
        assertThat(cartao.get("actions").toString()).contains("Action.OpenUrl", "/contratos/1");
    }

    @Test
    void parametroDaMetaSemQuebraDeLinhaNemEspacosRepetidos() {
        assertThat(MensageiroHttp.parametroMeta(" Linha 1 \n\n  Linha 2\tcom     espaços "))
                .isEqualTo("Linha 1 · Linha 2 com espaços");
    }
}
