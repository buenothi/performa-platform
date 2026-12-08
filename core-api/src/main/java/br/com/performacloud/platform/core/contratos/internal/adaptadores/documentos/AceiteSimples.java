package br.com.performacloud.platform.core.contratos.internal.adaptadores.documentos;

import java.util.UUID;

import org.springframework.stereotype.Component;

import br.com.performacloud.platform.core.contratos.internal.aplicacao.ProvedorAssinatura;

/**
 * Aceite simples (ADR-0007, MVP): não há envelope externo; o cliente lê o PDF no Smart Cloud e aceita, e o aceite
 * fica registrado no documento (usuário, data, IP, navegador e o hash do que ele viu).
 */
@Component
class AceiteSimples implements ProvedorAssinatura {

    @Override
    public String nome() {
        return "ACEITE_SIMPLES";
    }

    @Override
    public String enviar(UUID contratoId, String chaveDoArquivo, String hashSha256) {
        return null;
    }
}
