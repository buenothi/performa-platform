package br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia;

import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.data;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.instante;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.ts;
import static br.com.performacloud.platform.core.financeiro.internal.adaptadores.persistencia.Sql.uuid;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.financeiro.internal.dominio.Exercicio;
import br.com.performacloud.platform.core.financeiro.internal.dominio.ExercicioRepositorio;

@Repository
class ExercicioJdbc implements ExercicioRepositorio {

    private static final String SELECT = """
            select ano, status, resultado, lancamento_id, encerrado_em, encerrado_por, reaberto_em, reaberto_por,
                   motivo_reabertura
              from financeiro.exercicio
            """;

    private final JdbcClient jdbc;

    ExercicioJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Exercicio> listar() {
        return jdbc.sql(SELECT + " order by ano desc").query((rs, i) -> exercicio(rs)).list();
    }

    @Override
    public Optional<Exercicio> buscar(int ano) {
        return jdbc.sql(SELECT + " where ano = :ano").param("ano", ano).query((rs, i) -> exercicio(rs)).optional();
    }

    @Override
    public void salvar(Exercicio e) {
        jdbc.sql("""
                insert into financeiro.exercicio (ano, status, resultado, lancamento_id, encerrado_em, encerrado_por,
                    reaberto_em, reaberto_por, motivo_reabertura)
                values (:ano, :status, :resultado, :lancamento, :encerradoEm, :encerradoPor, :reabertoEm, :reabertoPor,
                    :motivo)
                on conflict (ano) do update set status = excluded.status, resultado = excluded.resultado,
                    lancamento_id = excluded.lancamento_id, encerrado_em = excluded.encerrado_em,
                    encerrado_por = excluded.encerrado_por, reaberto_em = excluded.reaberto_em,
                    reaberto_por = excluded.reaberto_por, motivo_reabertura = excluded.motivo_reabertura
                """).param("ano", e.ano()).param("status", e.status().name()).param("resultado", e.resultado())
                .param("lancamento", e.lancamentoId()).param("encerradoEm", ts(e.encerradoEm()))
                .param("encerradoPor", e.encerradoPor()).param("reabertoEm", ts(e.reabertoEm()))
                .param("reabertoPor", e.reabertoPor()).param("motivo", e.motivoReabertura()).update();
    }

    @Override
    public Optional<LocalDate> bloqueadoAte() {
        return jdbc.sql("select bloqueado_ate from financeiro.configuracao where id = 1")
                .query((rs, i) -> Optional.ofNullable(data(rs, "bloqueado_ate"))).single();
    }

    @Override
    public void bloquearAte(LocalDate data) {
        jdbc.sql("update financeiro.configuracao set bloqueado_ate = :d where id = 1").param("d", data(data)).update();
    }

    @Override
    public Optional<Integer> primeiroAnoComLancamento() {
        return jdbc.sql("select min(data) as primeira from financeiro.lancamento")
                .query((rs, i) -> Optional.ofNullable(rs.getDate("primeira")).map(Date::toLocalDate)
                        .map(LocalDate::getYear)).single();
    }

    private static Exercicio exercicio(ResultSet rs) throws SQLException {
        return new Exercicio(rs.getInt("ano"), Exercicio.Status.valueOf(rs.getString("status")),
                rs.getBigDecimal("resultado"), uuid(rs, "lancamento_id"), instante(rs, "encerrado_em"),
                rs.getString("encerrado_por"), instante(rs, "reaberto_em"), rs.getString("reaberto_por"),
                rs.getString("motivo_reabertura"));
    }
}
