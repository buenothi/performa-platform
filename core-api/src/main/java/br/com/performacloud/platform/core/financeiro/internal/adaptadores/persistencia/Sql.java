package br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Conversões repetidas entre Java e as colunas. */
final class Sql {

    private Sql() {
    }

    static Timestamp ts(Instant i) {
        return i == null ? null : Timestamp.from(i);
    }

    static Date data(LocalDate d) {
        return d == null ? null : Date.valueOf(d);
    }

    static Instant instante(ResultSet rs, String coluna) throws SQLException {
        Timestamp t = rs.getTimestamp(coluna);
        return t == null ? null : t.toInstant();
    }

    static LocalDate data(ResultSet rs, String coluna) throws SQLException {
        Date d = rs.getDate(coluna);
        return d == null ? null : d.toLocalDate();
    }

    static UUID uuid(ResultSet rs, String coluna) throws SQLException {
        return rs.getObject(coluna, UUID.class);
    }

    static <E extends Enum<E>> E enumeracao(Class<E> tipo, ResultSet rs, String coluna) throws SQLException {
        String v = rs.getString(coluna);
        return v == null ? null : Enum.valueOf(tipo, v);
    }

    static String nome(Enum<?> e) {
        return e == null ? null : e.name();
    }

    static String like(String busca) {
        return busca == null ? null
                : "%" + busca.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
