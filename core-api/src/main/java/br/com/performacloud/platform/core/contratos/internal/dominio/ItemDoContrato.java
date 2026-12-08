package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Linha do contrato: o que foi contratado e por quanto. Por enquanto texto livre; com o catálogo de produtos, passa a
 * apontar o produto e o preço congelado.
 *
 * @param valorUnitario    valor mensal por unidade
 * @param valorImplantacao valor único de implantação do item (zero se não houver)
 */
public record ItemDoContrato(String descricao, int quantidade, BigDecimal valorUnitario, BigDecimal valorImplantacao) {

    public ItemDoContrato {
        if (descricao == null || descricao.isBlank()) {
            throw new IllegalArgumentException("Descrição do item obrigatória");
        }
        descricao = descricao.trim();
        if (descricao.length() > 300) {
            throw new IllegalArgumentException("Descrição do item muito longa");
        }
        if (quantidade < 1) {
            throw new IllegalArgumentException("Quantidade do item deve ser pelo menos 1");
        }
        valorUnitario = dinheiro(valorUnitario, "Valor unitário");
        valorImplantacao = valorImplantacao == null ? BigDecimal.ZERO.setScale(2)
                : dinheiro(valorImplantacao, "Valor de implantação");
    }

    public BigDecimal valorMensal() {
        return valorUnitario.multiply(BigDecimal.valueOf(quantidade)).setScale(2, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal dinheiro(BigDecimal v, String campo) {
        if (v == null) {
            throw new IllegalArgumentException(campo + " obrigatório");
        }
        if (v.signum() < 0) {
            throw new IllegalArgumentException(campo + " não pode ser negativo");
        }
        if (v.scale() > 2 && v.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(campo + " tem mais de duas casas decimais");
        }
        return v.setScale(2, RoundingMode.UNNECESSARY);
    }
}
