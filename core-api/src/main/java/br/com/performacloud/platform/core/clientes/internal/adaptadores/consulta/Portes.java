package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import br.com.performacloud.platform.core.clientes.internal.dominio.Porte;

/** Traduz o porte como a Receita escreve ("MICRO EMPRESA", "EPP"...). "DEMAIS" fica sem porte: não distingue médio de grande. */
final class Portes {

    private Portes() {
    }

    static Porte daReceita(String porte) {
        if (porte == null) {
            return null;
        }
        return switch (porte.trim().toUpperCase()) {
            case "MICRO EMPRESA", "MICROEMPRESA", "ME", "MICRO" -> Porte.ME;
            case "EMPRESA DE PEQUENO PORTE", "EPP", "SMALL" -> Porte.EPP;
            default -> null;
        };
    }
}
