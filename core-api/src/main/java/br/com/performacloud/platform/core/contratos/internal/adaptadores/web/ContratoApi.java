package br.com.performacloud.platform.core.contratos.internal.adaptadores.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import br.com.performacloud.platform.core.contratos.internal.dominio.CondicoesDoContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.Contrato.DadosDoContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.DocumentoDoContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.IndiceReajuste;
import br.com.performacloud.platform.core.contratos.internal.dominio.ItemDoContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.MudancaDeStatus;
import br.com.performacloud.platform.core.contratos.internal.dominio.StatusContrato;
import br.com.performacloud.platform.core.contratos.internal.dominio.VersaoDoModelo;

/** Formatos de entrada e saída da API de contratos e modelos. */
final class ContratoApi {

    private ContratoApi() {
    }

    static String etag(long versao) {
        return "\"" + versao + "\"";
    }

    static long versao(String ifMatch) {
        try {
            return Long.parseLong(ifMatch.replace("W/", "").replace("\"", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("If-Match inválido");
        }
    }

    /** IP de quem aceitou: o BFF repassa o do navegador em X-Forwarded-For. */
    static String ip(HttpServletRequest request) {
        String encaminhado = request.getHeader("X-Forwarded-For");
        if (encaminhado != null && !encaminhado.isBlank()) {
            return encaminhado.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    record ItemJson(@NotBlank @Size(max = 300) String descricao, @Min(1) @Max(100_000) int quantidade,
                    @NotNull BigDecimal valorUnitario, BigDecimal valorImplantacao, BigDecimal valorMensal) {

        ItemDoContrato paraDominio() {
            return new ItemDoContrato(descricao, quantidade, valorUnitario, valorImplantacao);
        }

        static ItemJson de(ItemDoContrato i) {
            return new ItemJson(i.descricao(), i.quantidade(), i.valorUnitario(), i.valorImplantacao(),
                    i.valorMensal());
        }
    }

    record ContratoRequest(
            @NotNull UUID modeloId,
            UUID signatarioId,
            LocalDate vigenciaInicio,
            @Min(1) @Max(120) Integer vigenciaMeses,
            Boolean renovacaoAutomatica,
            IndiceReajuste indiceReajuste,
            @Min(0) @Max(365) Integer avisoPrevioDias,
            @Min(1) @Max(120) Integer fidelidadeMeses,
            @Valid @Size(max = 50) List<ItemJson> itens,
            Map<String, String> variaveisManuais) {

        DadosDoContrato paraDominio() {
            CondicoesDoContrato condicoes = new CondicoesDoContrato(vigenciaInicio,
                    vigenciaMeses == null ? CondicoesDoContrato.VIGENCIA_PADRAO_MESES : vigenciaMeses,
                    renovacaoAutomatica == null || renovacaoAutomatica, indiceReajuste,
                    avisoPrevioDias == null ? CondicoesDoContrato.AVISO_PREVIO_PADRAO_DIAS : avisoPrevioDias,
                    fidelidadeMeses);
            return new DadosDoContrato(signatarioId, condicoes,
                    itens == null ? List.of() : itens.stream().map(ItemJson::paraDominio).toList(),
                    variaveisManuais == null ? Map.of() : variaveisManuais);
        }
    }

    record MotivoRequest(@Size(max = 1000) String motivo) {
    }

    record AceiteRequest(@NotBlank @Size(max = 64) String hashSha256, boolean concordo) {
    }

    record ContratoResumo(UUID id, UUID empresaId, String empresa, String numero, StatusContrato status,
                          LocalDate vigenciaInicio, BigDecimal valorMensalTotal, Instant atualizadoEm) {

        static ContratoResumo de(Contrato c, String empresa) {
            return new ContratoResumo(c.id(), c.empresaId(), empresa, c.numero(), c.status(),
                    c.condicoes().vigenciaInicio(), c.valorMensalTotal(), c.atualizadoEm());
        }
    }

    /** Versão do modelo usada pelo contrato. Só o time Performa recebe. */
    record ModeloDoContrato(UUID id, String nome, int versao, List<String> variaveisManuais) {

        static ModeloDoContrato de(VersaoDoModelo v, String nome) {
            return new ModeloDoContrato(v.modeloId(), nome, v.numero(), v.variaveisManuais());
        }
    }

    record AceiteJson(Instant em, String usuarioId, String ip) {
    }

    record DocumentoJson(String hashSha256, Instant geradoEm, long tamanho, String provedorAssinatura,
                         AceiteJson aceite) {

        static DocumentoJson de(DocumentoDoContrato d) {
            if (d == null) {
                return null;
            }
            DocumentoDoContrato.Aceite a = d.aceite();
            return new DocumentoJson(d.hashSha256(), d.geradoEm(), d.tamanho(), d.provedorAssinatura(),
                    a == null ? null : new AceiteJson(a.em(), a.usuarioId(), a.ip()));
        }
    }

    record MudancaJson(StatusContrato de, StatusContrato para, String motivo, String atorTipo, Instant em) {

        static MudancaJson de(MudancaDeStatus m) {
            return new MudancaJson(m.de(), m.para(), m.motivo(), m.atorTipo(), m.em());
        }
    }

    record ContratoResponse(UUID id, UUID empresaId, String numero, StatusContrato status, ModeloDoContrato modelo,
                            UUID signatarioId, LocalDate vigenciaInicio, LocalDate vigenciaFim, int vigenciaMeses,
                            boolean renovacaoAutomatica, IndiceReajuste indiceReajuste, int avisoPrevioDias,
                            Integer fidelidadeMeses, List<ItemJson> itens, BigDecimal valorMensalTotal,
                            BigDecimal valorImplantacaoTotal, Map<String, String> variaveisManuais,
                            DocumentoJson documento, Instant ativadoEm, List<MudancaJson> historico,
                            Instant criadoEm, Instant atualizadoEm, long versao) {

        static ContratoResponse de(Contrato c, ModeloDoContrato modelo) {
            CondicoesDoContrato k = c.condicoes();
            return new ContratoResponse(c.id(), c.empresaId(), c.numero(), c.status(), modelo, c.signatarioId(),
                    k.vigenciaInicio(), k.vigenciaFim(), k.vigenciaMeses(), k.renovacaoAutomatica(),
                    k.indiceReajuste(), k.avisoPrevioDias(), k.fidelidadeMeses(),
                    c.itens().stream().map(ItemJson::de).toList(), c.valorMensalTotal(), c.valorImplantacaoTotal(),
                    c.variaveisManuais(), DocumentoJson.de(c.documento()), c.ativadoEm(),
                    c.historico().stream().map(MudancaJson::de).toList(), c.criadoEm(), c.atualizadoEm(),
                    c.versao());
        }
    }

    record PreviaResponse(String html, List<String> pendencias) {
    }
}
