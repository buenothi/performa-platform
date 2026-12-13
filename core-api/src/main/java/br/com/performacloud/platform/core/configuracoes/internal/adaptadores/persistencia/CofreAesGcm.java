package br.com.performacloud.platform.core.configuracoes.internal.adaptadores.persistencia;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import br.com.performacloud.platform.core.configuracoes.Segredos;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.Cofre;

/**
 * Cofre com AES-256-GCM e chave vinda de {@code PERFORMA_CHAVE_SEGREDOS} (32 bytes em Base64). Formato gravado:
 * {@code v1:} + Base64(IV de 12 bytes + texto cifrado com a tag). O contexto do campo entra como dado associado (AAD).
 * Perder a chave = perder os segredos: guarde-a junto com o backup do banco, mas fora dele.
 */
@Component
class CofreAesGcm implements Cofre, Segredos {

    private static final String PREFIXO = "v1:";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final SecretKey chave;

    CofreAesGcm(@Value("${performa.segredos.chave:}") String chaveBase64) {
        if (chaveBase64 == null || chaveBase64.isBlank()) {
            this.chave = null;
            return;
        }
        byte[] bytes = Base64.getDecoder().decode(chaveBase64.trim());
        if (bytes.length != 32) {
            throw new IllegalStateException("PERFORMA_CHAVE_SEGREDOS precisa ter 32 bytes em Base64 (openssl rand -base64 32)");
        }
        this.chave = new SecretKeySpec(bytes, "AES");
    }

    @Override
    public boolean disponivel() {
        return chave != null;
    }

    @Override
    public String cifrar(String texto, String contexto) {
        exigirChave();
        try {
            byte[] iv = new byte[12];
            ALEATORIO.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, chave, new GCMParameterSpec(128, iv));
            c.updateAAD(contexto.getBytes(StandardCharsets.UTF_8));
            byte[] cifrado = c.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            byte[] saida = new byte[iv.length + cifrado.length];
            System.arraycopy(iv, 0, saida, 0, iv.length);
            System.arraycopy(cifrado, 0, saida, iv.length, cifrado.length);
            return PREFIXO + Base64.getEncoder().encodeToString(saida);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Falha ao cifrar segredo", e);
        }
    }

    @Override
    public String decifrar(String valor, String contexto) {
        exigirChave();
        if (valor == null || !valor.startsWith(PREFIXO)) {
            throw new IllegalStateException("Segredo em formato desconhecido");
        }
        try {
            byte[] dados = Base64.getDecoder().decode(valor.substring(PREFIXO.length()));
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, chave, new GCMParameterSpec(128, dados, 0, 12));
            c.updateAAD(contexto.getBytes(StandardCharsets.UTF_8));
            return new String(c.doFinal(dados, 12, dados.length - 12), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Não foi possível decifrar o segredo: a chave mudou?", e);
        }
    }

    private void exigirChave() {
        if (chave == null) {
            throw new IllegalStateException("PERFORMA_CHAVE_SEGREDOS não configurada");
        }
    }
}
