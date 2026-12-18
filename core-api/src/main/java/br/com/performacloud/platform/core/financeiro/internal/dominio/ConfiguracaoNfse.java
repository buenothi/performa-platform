package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;

/**
 * Regras da NFS-e. A nota sai pela conta do Asaas, que já sabe se emite na Prefeitura de São Paulo (Nota Fiscal
 * Paulistana) ou no Emissor Nacional; aqui ficam o serviço, as alíquotas e quando emitir.
 *
 * @param emitirQuando        na emissão da cobrança (competência), no recebimento ou só à mão
 * @param emitirDesde         cobranças de competências anteriores não ganham nota automática (evita emitir o passado)
 * @param servicoMunicipalId  id do serviço na lista da prefeitura (quando o Asaas oferece a lista)
 * @param servicoMunicipalCodigo código do serviço (Emissor Nacional, ou prefeitura sem lista)
 * @param descricaoServico    modelo do texto da nota: {{descricao}}, {{competencia}}, {{contrato}}, {{empresa}}
 * @param iss                 alíquota do ISS (São Paulo: 2% a 5%; no Simples, a da faixa)
 * @param nbsCodigo           reforma tributária (IBS/CBS): código NBS, situação, classificação e indicador da operação
 * @param provisionarTributos lança, na nota autorizada, a provisão dos tributos sobre a receita
 * @param aliquotaProvisao    percentual provisionado (no Simples, a alíquota efetiva do DAS)
 */
public record ConfiguracaoNfse(boolean ativa, MomentoDaNota emitirQuando, LocalDate emitirDesde,
                               String servicoMunicipalId, String servicoMunicipalCodigo, String servicoMunicipalNome,
                               String descricaoServico, String observacoes, BigDecimal iss, BigDecimal pis,
                               BigDecimal cofins, BigDecimal csll, BigDecimal ir, BigDecimal inss, String nbsCodigo,
                               String situacaoTributaria, String classificacaoTributaria, String indicadorOperacao,
                               boolean provisionarTributos, BigDecimal aliquotaProvisao, Instant atualizadoEm,
                               String atualizadoPor, long versao) {

    private static final BigDecimal CEM = new BigDecimal("100");
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    public enum MomentoDaNota { EMISSAO, RECEBIMENTO, MANUAL }

    public ConfiguracaoNfse {
        if (emitirQuando == null) {
            emitirQuando = MomentoDaNota.RECEBIMENTO;
        }
        if (emitirDesde == null) {
            throw new IllegalArgumentException("Informe a partir de qual competência emitir notas");
        }
        emitirDesde = emitirDesde.withDayOfMonth(1);
        servicoMunicipalId = Textos.opcional(servicoMunicipalId, "Id do serviço municipal", 60);
        servicoMunicipalCodigo = Textos.opcional(servicoMunicipalCodigo, "Código do serviço", 30);
        servicoMunicipalNome = Textos.opcional(servicoMunicipalNome, "Nome do serviço", 300);
        descricaoServico = Textos.obrigatorio(descricaoServico, "Descrição do serviço na nota", 1000);
        observacoes = Textos.opcional(observacoes, "Observações", 1000);
        iss = percentual(iss, "ISS", new BigDecimal("5"));
        pis = percentual(pis, "PIS", CEM);
        cofins = percentual(cofins, "COFINS", CEM);
        csll = percentual(csll, "CSLL", CEM);
        ir = percentual(ir, "IR", CEM);
        inss = percentual(inss, "INSS", CEM);
        nbsCodigo = Textos.opcional(nbsCodigo, "Código NBS", 20);
        situacaoTributaria = Textos.opcional(situacaoTributaria, "Situação tributária", 10);
        classificacaoTributaria = Textos.opcional(classificacaoTributaria, "Classificação tributária", 20);
        indicadorOperacao = Textos.opcional(indicadorOperacao, "Indicador da operação", 10);
        aliquotaProvisao = percentual(aliquotaProvisao, "Alíquota da provisão", CEM);
        if (ativa && servicoMunicipalId == null && servicoMunicipalCodigo == null) {
            throw new IllegalArgumentException("Para emitir notas, informe o serviço municipal (id da lista do Asaas ou "
                    + "código do serviço)");
        }
        if (provisionarTributos && aliquotaProvisao.signum() == 0) {
            throw new IllegalArgumentException("Informe a alíquota da provisão dos tributos");
        }
    }

    private static BigDecimal percentual(BigDecimal v, String campo, BigDecimal maximo) {
        BigDecimal x = v == null ? BigDecimal.ZERO : v;
        if (x.signum() < 0 || x.compareTo(maximo) > 0) {
            throw new IllegalArgumentException(campo + " deve ficar entre 0% e " + maximo.stripTrailingZeros()
                    .toPlainString() + "%");
        }
        return x;
    }

    /** Texto da nota a partir do modelo. */
    public String descricaoPara(String descricaoCobranca, LocalDate competencia, String contrato, String empresa) {
        YearMonth m = YearMonth.from(competencia);
        String mes = m.getMonth().getDisplayName(TextStyle.FULL, PT_BR) + "/" + m.getYear();
        String texto = descricaoServico.replace("{{descricao}}", nulo(descricaoCobranca))
                .replace("{{competencia}}", mes).replace("{{contrato}}", nulo(contrato))
                .replace("{{empresa}}", nulo(empresa));
        return texto.length() > 1000 ? texto.substring(0, 1000) : texto;
    }

    /** Provisão dos tributos de uma nota no valor dado. */
    public BigDecimal provisao(BigDecimal valor) {
        return provisionarTributos ? Dinheiro.duasCasas(valor.multiply(aliquotaProvisao).divide(CEM)) : Dinheiro.ZERO;
    }

    private static String nulo(String s) {
        return s == null ? "" : s;
    }
}
