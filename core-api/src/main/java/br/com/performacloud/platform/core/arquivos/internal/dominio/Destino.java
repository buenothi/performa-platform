package br.com.performacloud.platform.core.arquivos.internal.dominio;

import java.util.Optional;

/** Onde os arquivos podem ficar. Cada destino externo usa as credenciais de uma integração de Configurações. */
public enum Destino {

    BANCO("Banco de dados", null),
    S3("S3 / MinIO", "ARMAZENAMENTO_S3"),
    GOOGLE_DRIVE("Google Drive", "GOOGLE_DRIVE"),
    DROPBOX("Dropbox", "DROPBOX");

    private final String nome;
    private final String integracao;

    Destino(String nome, String integracao) {
        this.nome = nome;
        this.integracao = integracao;
    }

    public String nome() {
        return nome;
    }

    /** Tipo da integração com as credenciais; vazio no banco, que não precisa de nenhuma. */
    public Optional<String> integracao() {
        return Optional.ofNullable(integracao);
    }

    public static Destino de(String valor) {
        for (Destino d : values()) {
            if (d.name().equalsIgnoreCase(valor) || d.name().replace('_', '-').equalsIgnoreCase(valor)) {
                return d;
            }
        }
        throw new IllegalArgumentException("Destino desconhecido: " + valor + ". Use BANCO, S3, GOOGLE_DRIVE ou DROPBOX");
    }
}
