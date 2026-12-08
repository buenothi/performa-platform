package br.com.performacloud.platform.auth.usuarios;

import java.sql.Array;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.auth.usuarios.GestaoDeUsuarios.RegraDeUsuario;

/**
 * Regras de acesso do time (Configurações &gt; Acesso): validade do link de convite e domínios de e-mail liberados.
 * Sem nada salvo, vale {@code performa.auth.convite-validade} e qualquer domínio.
 */
@Service
@Transactional
public class ConfiguracaoDeAcesso {

    public static final int HORAS_MAXIMAS = 720;

    private final JdbcClient jdbc;
    private final Duration validadePadrao;

    ConfiguracaoDeAcesso(JdbcClient jdbc, @Value("${performa.auth.convite-validade:72h}") Duration validadePadrao) {
        this.jdbc = jdbc;
        this.validadePadrao = validadePadrao;
    }

    public record Regras(int validadeConviteHoras, List<String> dominiosLiberados, Instant atualizadoEm) {

        public Duration validadeDoConvite() {
            return Duration.ofHours(validadeConviteHoras);
        }

        /** Vazio libera qualquer domínio. */
        public boolean permite(String email) {
            if (dominiosLiberados.isEmpty()) {
                return true;
            }
            String dominio = email.substring(email.lastIndexOf('@') + 1).toLowerCase(Locale.ROOT);
            return dominiosLiberados.contains(dominio);
        }
    }

    @Transactional(readOnly = true)
    public Regras atuais() {
        return jdbc.sql("select validade_convite_horas, dominios_liberados, atualizado_em from identidade.configuracao_acesso where id = 1")
                .query((rs, i) -> new Regras(rs.getInt(1), lista(rs.getArray(2)), rs.getTimestamp(3).toInstant()))
                .optional()
                .orElseGet(() -> new Regras((int) Math.max(1, validadePadrao.toHours()), List.of(), null));
    }

    public Regras salvar(int validadeConviteHoras, List<String> dominios, UUID quem) {
        if (validadeConviteHoras < 1 || validadeConviteHoras > HORAS_MAXIMAS) {
            throw new RegraDeUsuario("A validade do convite vai de 1 a " + HORAS_MAXIMAS + " horas (30 dias)", false);
        }
        List<String> normalizados = normalizar(dominios);
        jdbc.sql("""
                        insert into identidade.configuracao_acesso (id, validade_convite_horas, dominios_liberados, atualizado_em, atualizado_por)
                        values (1, :h, :d, :em, :quem)
                        on conflict (id) do update set validade_convite_horas = excluded.validade_convite_horas,
                            dominios_liberados = excluded.dominios_liberados, atualizado_em = excluded.atualizado_em,
                            atualizado_por = excluded.atualizado_por
                        """)
                .param("h", validadeConviteHoras)
                .param("d", normalizados.toArray(String[]::new))
                .param("em", Timestamp.from(Instant.now()))
                .param("quem", quem)
                .update();
        return atuais();
    }

    static List<String> normalizar(List<String> dominios) {
        if (dominios == null) {
            return List.of();
        }
        LinkedHashSet<String> saida = new LinkedHashSet<>();
        for (String d : dominios) {
            if (d == null || d.isBlank()) {
                continue;
            }
            String v = d.trim().toLowerCase(Locale.ROOT);
            if (v.startsWith("@")) {
                v = v.substring(1);
            }
            if (!v.matches("([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}")) {
                throw new RegraDeUsuario("Domínio inválido: " + d.trim(), false);
            }
            saida.add(v);
        }
        if (saida.size() > 50) {
            throw new RegraDeUsuario("No máximo 50 domínios", false);
        }
        return List.copyOf(saida);
    }

    private static List<String> lista(Array array) throws SQLException {
        return array == null ? List.of() : Arrays.asList((String[]) array.getArray());
    }
}
