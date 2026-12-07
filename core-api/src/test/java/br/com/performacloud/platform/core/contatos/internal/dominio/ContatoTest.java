package br.com.performacloud.platform.core.contatos.internal.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import br.com.performacloud.platform.core.contatos.internal.dominio.Contato.DadosContato;

/** Regras do contato, sem Spring nem banco. */
class ContatoTest {

    private static final Instant AGORA = Instant.parse("2026-12-07T12:00:00Z");

    @Test
    void normalizaEmailETelefoneEGuardaOMomentoDoConsentimento() {
        Contato c = Contato.novo(UUID.randomUUID(), UUID.randomUUID(), new DadosContato(" Ana ", null,
                "Ana@Exemplo.COM", "+55 (11) 98888-7777", null, null, Set.of(PapelContato.SIGNATARIO), true),
                "u1", AGORA);

        assertThat(c.nome()).isEqualTo("Ana");
        assertThat(c.email()).isEqualTo("ana@exemplo.com");
        assertThat(c.telefone()).isEqualTo("11988887777");
        assertThat(c.consentimentoComunicacaoEm()).isEqualTo(AGORA);
    }

    @Test
    void exigeAoMenosUmMeioDeContato() {
        assertThatThrownBy(() -> Contato.novo(UUID.randomUUID(), UUID.randomUUID(),
                new DadosContato("Ana", null, null, null, null, null, Set.of(), false), "u1", AGORA))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anonimizarApagaDadosPessoaisEImpedeEdicao() {
        Contato c = Contato.novo(UUID.randomUUID(), UUID.randomUUID(), new DadosContato("Ana", "529.982.247-25",
                "ana@exemplo.com", null, null, "Sócia", Set.of(PapelContato.FOCAL), true), "u1", AGORA);

        c.anonimizar("u2", AGORA);

        assertThat(c.nome()).isEqualTo(Contato.NOME_ANONIMO);
        assertThat(c.cpf()).isNull();
        assertThat(c.email()).isNull();
        assertThat(c.papeis()).isEmpty();
        assertThat(c.excluidoEm()).isEqualTo(AGORA);
        assertThatThrownBy(() -> c.atualizar(new DadosContato("Ana", null, "a@b.com", null, null, null, Set.of(),
                false), "u2", AGORA)).isInstanceOf(IllegalArgumentException.class);
    }
}
