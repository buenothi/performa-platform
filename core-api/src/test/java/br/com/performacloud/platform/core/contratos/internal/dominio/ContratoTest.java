package br.com.performacloud.platform.core.contratos.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato.Ator;
import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato.DadosDoContrato;

class ContratoTest {

    private static final Instant AGORA = Instant.parse("2026-12-08T12:00:00Z");
    private static final Ator COMERCIAL = new Ator("ana", "OPERADOR");
    private static final Ator CLIENTE = new Ator("carla", "CLIENTE");
    private static final UUID VERSAO = UUID.randomUUID();

    @Test
    void cicloCompletoDoRascunhoAoAtivo() {
        Contrato c = novo(LocalDate.of(2027, 1, 1));
        assertThat(c.status()).isEqualTo(StatusContrato.RASCUNHO);
        assertThat(c.valorMensalTotal()).isEqualByComparingTo("1250.00");
        assertThat(c.valorImplantacaoTotal()).isEqualByComparingTo("800.00");
        assertThat(c.visivelAoCliente()).isFalse();

        c.enviarParaAssinatura(documento("abc"), COMERCIAL, AGORA);
        assertThat(c.status()).isEqualTo(StatusContrato.AGUARDANDO_ASSINATURA);
        assertThat(c.visivelAoCliente()).isTrue();
        assertThatThrownBy(() -> c.editar(VERSAO, dados(null), COMERCIAL, AGORA))
                .isInstanceOf(TransicaoInvalidaException.class);

        c.registrarAceite(aceite("ABC"), CLIENTE, AGORA);
        assertThat(c.status()).isEqualTo(StatusContrato.ASSINADO);
        assertThat(c.documento().aceite().usuarioId()).isEqualTo("carla");
        assertThat(c.prontoParaAtivar(LocalDate.of(2026, 12, 31))).isFalse();
        assertThat(c.prontoParaAtivar(LocalDate.of(2027, 1, 1))).isTrue();

        c.ativar(Ator.SISTEMA, AGORA);
        assertThat(c.status()).isEqualTo(StatusContrato.ATIVO);
        assertThat(c.historico()).extracting(MudancaDeStatus::para).containsExactly(StatusContrato.RASCUNHO,
                StatusContrato.AGUARDANDO_ASSINATURA, StatusContrato.ASSINADO, StatusContrato.ATIVO);
    }

    @Test
    void aceiteDeOutroDocumentoERecusado() {
        Contrato c = novo(LocalDate.of(2027, 1, 1));
        c.enviarParaAssinatura(documento("abc"), COMERCIAL, AGORA);

        assertThatThrownBy(() -> c.registrarAceite(aceite("outro"), CLIENTE, AGORA))
                .isInstanceOf(DocumentoDivergenteException.class);
        assertThat(c.status()).isEqualTo(StatusContrato.AGUARDANDO_ASSINATURA);
    }

    @Test
    void reabrirDescartaODocumentoEExigeMotivo() {
        Contrato c = novo(LocalDate.of(2027, 1, 1));
        c.enviarParaAssinatura(documento("abc"), COMERCIAL, AGORA);

        assertThatThrownBy(() -> c.reabrir(" ", COMERCIAL, AGORA)).isInstanceOf(IllegalArgumentException.class);
        c.reabrir("Cliente pediu outro plano", COMERCIAL, AGORA);

        assertThat(c.status()).isEqualTo(StatusContrato.RASCUNHO);
        assertThat(c.documento()).isNull();
        assertThat(c.historico().getLast().motivo()).isEqualTo("Cliente pediu outro plano");
    }

    @Test
    void cancelarSoAntesDaAssinatura() {
        Contrato c = novo(LocalDate.of(2027, 1, 1));
        c.cancelar("Desistiu", COMERCIAL, AGORA);
        assertThat(c.status()).isEqualTo(StatusContrato.CANCELADO);
        assertThat(c.visivelAoCliente()).isFalse();

        Contrato assinado = novo(LocalDate.of(2027, 1, 1));
        assinado.enviarParaAssinatura(documento("abc"), COMERCIAL, AGORA);
        assinado.registrarAceite(aceite("abc"), CLIENTE, AGORA);
        assertThatThrownBy(() -> assinado.cancelar("x", COMERCIAL, AGORA))
                .isInstanceOf(TransicaoInvalidaException.class);
    }

    @Test
    void pendenciasDoProprioContrato() {
        Contrato c = Contrato.novo(UUID.randomUUID(), UUID.randomUUID(), "PC-2026-0001", VERSAO,
                new DadosDoContrato(null, condicoes(null), List.of(), Map.of()), COMERCIAL, AGORA);
        VersaoDoModelo modelo = new VersaoDoModelo(VERSAO, UUID.randomUUID(), 1, "", List.of(), List.of("prazo"),
                AGORA, "ana");

        assertThat(c.pendencias(modelo)).containsExactly("Inclua pelo menos um item no contrato",
                "Informe o início da vigência", "Preencha o campo \"prazo\" exigido pelo modelo");
    }

    @Test
    void validaItensECondicoes() {
        assertThatThrownBy(() -> new ItemDoContrato("x", 0, BigDecimal.ONE, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ItemDoContrato("x", 1, new BigDecimal("1.001"), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CondicoesDoContrato(null, 12, true, null, 30, 24))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(condicoes(LocalDate.of(2027, 1, 1)).vigenciaFim()).isEqualTo(LocalDate.of(2027, 12, 31));
    }

    private static Contrato novo(LocalDate inicio) {
        return Contrato.novo(UUID.randomUUID(), UUID.randomUUID(), "PC-2026-0001", VERSAO, dados(inicio), COMERCIAL,
                AGORA);
    }

    private static DadosDoContrato dados(LocalDate inicio) {
        return new DadosDoContrato(null, condicoes(inicio), List.of(
                new ItemDoContrato("Plano Essencial", 10, new BigDecimal("125"), new BigDecimal("800"))),
                Map.of("prazo", "30 dias"));
    }

    private static CondicoesDoContrato condicoes(LocalDate inicio) {
        return new CondicoesDoContrato(inicio, 12, true, IndiceReajuste.IPCA, 30, null);
    }

    private static DocumentoDoContrato documento(String hash) {
        return new DocumentoDoContrato(UUID.randomUUID(), VERSAO, Map.of(), hash, "k", 10, AGORA, "ana",
                "ACEITE_SIMPLES", null);
    }

    private static DocumentoDoContrato.Aceite aceite(String hash) {
        return new DocumentoDoContrato.Aceite("carla", AGORA, "203.0.113.9", "Firefox", hash);
    }
}
