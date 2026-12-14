package br.com.performacloud.platform.core.arquivos.internal.dominio;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Pastas e nome do arquivo para pessoas (Drive, Dropbox). Tira caracteres que algum destino recusa e limita o
 * tamanho de cada parte.
 */
public final class CaminhoLegivel {

    private static final int LIMITE_DA_PARTE = 120;

    private CaminhoLegivel() {
    }

    /** Partes já limpas: as pastas e, por último, o nome do arquivo. Nunca vazio. */
    public static List<String> partes(String caminhoLegivel, String chave) {
        String origem = caminhoLegivel == null || caminhoLegivel.isBlank() ? chave : caminhoLegivel;
        List<String> partes = new ArrayList<>();
        for (String p : origem.split("/")) {
            String limpa = limpar(p);
            if (!limpa.isEmpty()) {
                partes.add(limpa);
            }
        }
        if (partes.isEmpty()) {
            partes.add("arquivo");
        }
        return partes;
    }

    static String limpar(String parte) {
        String s = Normalizer.normalize(parte, Normalizer.Form.NFC)
                .replaceAll("[\\\\:*?\"<>|\\p{Cntrl}]", "-")
                .replaceAll("\\s+", " ")
                .strip();
        while (s.startsWith(".")) {
            s = s.substring(1);
        }
        s = s.strip();
        return s.length() > LIMITE_DA_PARTE ? s.substring(0, LIMITE_DA_PARTE).strip() : s;
    }
}
