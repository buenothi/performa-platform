package br.com.performacloud.platform.core.clientes.internal.dominio;

import java.util.Locale;

/**
 * Endereço da empresa (value object). Normaliza e valida na construção: CEP e código IBGE só com dígitos,
 * UF em maiúsculas, campos opcionais vazios viram {@code null}. Dois endereços iguais em conteúdo são iguais.
 */
public record Endereco(TipoEndereco tipo, String cep, String logradouro, String numero, String complemento,
                       String bairro, String municipio, String codigoIbge, String uf) {

    public Endereco {
        if (tipo == null) {
            throw new IllegalArgumentException("Tipo do endereço obrigatório");
        }
        cep = digitos(cep);
        if (cep.length() != 8) {
            throw new IllegalArgumentException("CEP deve ter 8 dígitos");
        }
        String ibge = digitos(codigoIbge);
        if (!ibge.isEmpty() && ibge.length() != 7) {
            throw new IllegalArgumentException("Código IBGE do município deve ter 7 dígitos");
        }
        codigoIbge = ibge.isEmpty() ? null : ibge;
        uf = obrigatorio(uf, "UF").toUpperCase(Locale.ROOT);
        if (!uf.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException("UF inválida");
        }
        logradouro = obrigatorio(logradouro, "Logradouro");
        numero = obrigatorio(numero, "Número");
        complemento = opcional(complemento);
        bairro = opcional(bairro);
        municipio = obrigatorio(municipio, "Município");
    }

    private static String digitos(String s) {
        return s == null ? "" : s.replaceAll("\\D", "");
    }

    private static String obrigatorio(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(campo + " obrigatório no endereço");
        }
        return valor.trim();
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
