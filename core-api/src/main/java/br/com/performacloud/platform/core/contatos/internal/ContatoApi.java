package br.com.performacloud.platform.core.contatos.internal;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import br.com.performacloud.platform.core.contatos.internal.Contato.DadosContato;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Formatos de entrada e saída da API de contatos, comuns às duas faces. */
final class ContatoApi {

    private ContatoApi() {
    }

    static String etag(Contato c) {
        return "\"" + c.getVersao() + "\"";
    }

    static long versao(String ifMatch) {
        try {
            return Long.parseLong(ifMatch.replace("W/", "").replace("\"", "").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("If-Match inválido");
        }
    }

    record ContatoRequest(
            @NotBlank @Size(max = 200) String nome,
            @Size(max = 14) String cpf,
            @Size(max = 200) String email,
            @Size(max = 20) String telefone,
            @Size(max = 20) String whatsapp,
            @Size(max = 100) String cargo,
            Set<PapelContato> papeis,
            Boolean consentimentoComunicacao) {

        DadosContato paraDominio() {
            return new DadosContato(nome, cpf, email, telefone, whatsapp, cargo, papeis == null ? Set.of() : papeis,
                    Boolean.TRUE.equals(consentimentoComunicacao));
        }
    }

    record ContatoResponse(UUID id, UUID empresaId, String nome, String cpf, String email, String telefone,
                           String whatsapp, String cargo, Set<PapelContato> papeis, boolean usuario,
                           Instant consentimentoComunicacaoEm, Instant criadoEm, Instant atualizadoEm, long versao) {

        static ContatoResponse de(Contato c) {
            return new ContatoResponse(c.getId(), c.getEmpresaId(), c.getNome(), c.getCpf(), c.getEmail(),
                    c.getTelefone(), c.getWhatsapp(), c.getCargo(), c.getPapeis(), c.getUsuarioId() != null,
                    c.getConsentimentoComunicacaoEm(), c.getCriadoEm(), c.getAtualizadoEm(), c.getVersao());
        }
    }
}
