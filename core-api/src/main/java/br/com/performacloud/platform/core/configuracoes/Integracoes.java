package br.com.performacloud.platform.core.configuracoes;

import java.util.Map;
import java.util.Optional;

/** Credenciais das integrações configuradas em Configurações, para os módulos que falam com Asaas, Clicksign etc. */
public interface Integracoes {

    /**
     * Credenciais de uma integração ativa, com os segredos já decifrados. Vazio se não está configurada ou está
     * desligada.
     *
     * @param tipo {@code ASAAS}, {@code CLICKSIGN}, {@code WHATSAPP_OFICIAL}, {@code EVOLUTION}, {@code ARMAZENAMENTO_S3},
     *             {@code GOOGLE_DRIVE}, {@code DROPBOX}, {@code SLACK}, {@code TEAMS}, {@code GOOGLE_AGENDA} ou
     *             {@code MICROSOFT_AGENDA}
     */
    Optional<Credenciais> ativa(String tipo);

    /** @param valores parâmetros e segredos por nome do campo (ex.: {@code api_key}) */
    record Credenciais(String tipo, String ambiente, Map<String, String> valores) {
    }
}
