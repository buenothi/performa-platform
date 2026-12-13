package br.com.performacloud.platform.core.vendas.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class LeadTest {

    private static final Instant AGORA = Instant.parse("2026-12-13T12:00:00Z");
    private static final Pessoa MARIANA = new Pessoa("u-1", "Mariana");

    private static Lead.Dados dados(Canal canal) {
        return new Lead.Dados("  Carla Moraes ", "Silva & Moraes", "12.345.678/0001-95", null, "Carla@Exemplo.com.br",
                "(11) 99999-8888", null, canal, "Black Friday", new BigDecimal("890.5"), null);
    }

    @Test
    void novoComecaEmNovoELimpaOsCampos() {
        Lead l = Lead.novo(UUID.randomUUID(), dados(Canal.LINKEDIN), null, MARIANA, "u-1", AGORA);
        assertThat(l.estagio()).isEqualTo(EstagioDoLead.NOVO);
        assertThat(l.nome()).isEqualTo("Carla Moraes");
        assertThat(l.documento()).isEqualTo("12345678000195");
        assertThat(l.email()).isEqualTo("carla@exemplo.com.br");
        assertThat(l.telefone()).isEqualTo("11999998888");
        assertThat(l.valorEstimado()).isEqualByComparingTo("890.50");
        assertThat(l.responsavel()).isEqualTo(MARIANA);
    }

    @Test
    void validaCamposObrigatoriosEFormatos() {
        assertThatThrownBy(() -> Lead.novo(UUID.randomUUID(), dados(null), null, null, "u", AGORA))
                .hasMessageContaining("canal");
        Lead.Dados semNome = new Lead.Dados(" ", null, null, null, null, null, null, Canal.SITE, null, null, null);
        assertThatThrownBy(() -> Lead.novo(UUID.randomUUID(), semNome, null, null, "u", AGORA)).hasMessageContaining("nome");
        Lead.Dados docRuim = new Lead.Dados("X", null, "123", null, null, null, null, Canal.SITE, null, null, null);
        assertThatThrownBy(() -> Lead.novo(UUID.randomUUID(), docRuim, null, null, "u", AGORA)).hasMessageContaining("CNPJ");
        Lead.Dados emailRuim = new Lead.Dados("X", null, null, null, "x@", null, null, Canal.SITE, null, null, null);
        assertThatThrownBy(() -> Lead.novo(UUID.randomUUID(), emailRuim, null, null, "u", AGORA)).hasMessageContaining("E-mail");
    }

    @Test
    void perdidoExigeMotivoEVoltarAoFunilApagaOMotivo() {
        Lead l = Lead.novo(UUID.randomUUID(), dados(Canal.FACEBOOK), null, null, "u", AGORA);
        assertThatThrownBy(() -> l.moverPara(EstagioDoLead.PERDIDO, " ", "u", AGORA)).hasMessageContaining("motivo");
        assertThat(l.moverPara(EstagioDoLead.PERDIDO, "Sem orçamento", "u", AGORA.plusSeconds(60))).contains(EstagioDoLead.NOVO);
        assertThat(l.motivoPerda()).isEqualTo("Sem orçamento");
        assertThat(l.estagioDesde()).isEqualTo(AGORA.plusSeconds(60));
        l.moverPara(EstagioDoLead.EM_CONTATO, null, "u", AGORA);
        assertThat(l.motivoPerda()).isNull();
        assertThat(l.moverPara(EstagioDoLead.EM_CONTATO, null, "u", AGORA)).isEmpty();
    }

    @Test
    void converterMarcaGanhoUmaVezSoETravaOEstagio() {
        Lead l = Lead.novo(UUID.randomUUID(), dados(Canal.WHATSAPP), null, null, "u", AGORA);
        UUID empresa = UUID.randomUUID();
        assertThat(l.converter(empresa, "u", AGORA)).isTrue();
        assertThat(l.estagio()).isEqualTo(EstagioDoLead.GANHO);
        assertThat(l.empresaId()).isEqualTo(empresa);
        assertThatThrownBy(() -> l.converter(UUID.randomUUID(), "u", AGORA)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> l.moverPara(EstagioDoLead.PROPOSTA, null, "u", AGORA)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void perdidoNaoViraEmpresa() {
        Lead l = Lead.novo(UUID.randomUUID(), dados(Canal.SITE), null, null, "u", AGORA);
        l.moverPara(EstagioDoLead.PERDIDO, "Fechou com outro", "u", AGORA);
        assertThatThrownBy(() -> l.converter(UUID.randomUUID(), "u", AGORA)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void tarefaConcluidaViraInteracaoDoMesmoTipo() {
        Tarefa t = Tarefa.nova(UUID.randomUUID(), UUID.randomUUID(),
                new Tarefa.Dados(TipoDeTarefa.LIGACAO, "Ligar para apresentar", AGORA, MARIANA), "u", AGORA);
        assertThat(t.atrasada(AGORA.plusSeconds(1))).isTrue();
        t.concluir("u", AGORA);
        assertThat(t.atrasada(AGORA.plusSeconds(1))).isFalse();
        Interacao i = Interacao.daTarefa(UUID.randomUUID(), t, "Pediu proposta", MARIANA, AGORA);
        assertThat(i.tipo()).isEqualTo(TipoDeInteracao.LIGACAO);
        assertThat(i.descricao()).isEqualTo("Ligar para apresentar\nPediu proposta");
        assertThatThrownBy(() -> t.concluir("u", AGORA)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> Interacao.manual(UUID.randomUUID(), t.leadId(), TipoDeInteracao.CONVERSAO, "x", MARIANA, AGORA))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
