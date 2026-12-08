package br.com.performacloud.platform.core.catalogo;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** O que outros módulos podem perguntar ao Catálogo. */
public interface CatalogoDeServicos {

    /** Serviços ativos, na ordem do catálogo. */
    List<ServicoDoCatalogo> ativos();

    /**
     * @param codigo identificador estável (ex.: {@code whatsapp_oficial}), usado por provisionamento e integrações
     * @param cobranca {@code MENSAL} (valor fixo por mês) ou {@code POR_USUARIO} (valor por usuário por mês)
     */
    record ServicoDoCatalogo(UUID id, String codigo, String nome, String descricao, String cobranca,
                             BigDecimal valorMensal, BigDecimal valorImplantacao) {
    }
}
