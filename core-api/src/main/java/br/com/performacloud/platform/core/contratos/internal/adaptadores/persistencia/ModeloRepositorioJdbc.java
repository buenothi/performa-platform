package br.com.performacloud.platform.core.contratos.internal.adaptadores.persistencia;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import br.com.performacloud.platform.core.contratos.internal.dominio.Modelo;
import br.com.performacloud.platform.core.contratos.internal.dominio.ModeloRepositorio;
import br.com.performacloud.platform.core.contratos.internal.dominio.VersaoDoModelo;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/**
 * Adaptador JDBC da porta {@link ModeloRepositorio}. SQL explícito: o agregado tem versões imutáveis e só cresce,
 * e o lock otimista é um {@code update ... where versao = ?}.
 */
@Repository
class ModeloRepositorioJdbc implements ModeloRepositorio {

    private final JdbcClient jdbc;

    ModeloRepositorioJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Modelo> listar() {
        return carregar(jdbc.sql("select * from contratos.modelo order by lower(nome)").query(this::linha).list());
    }

    @Override
    public Optional<Modelo> buscar(UUID id) {
        return carregar(jdbc.sql("select * from contratos.modelo where id = :id").param("id", id)
                .query(this::linha).list()).stream().findFirst();
    }

    @Override
    public Optional<VersaoDoModelo> buscarVersao(UUID versaoId) {
        return jdbc.sql("select * from contratos.modelo_versao where id = :id").param("id", versaoId)
                .query(ModeloRepositorioJdbc::versao).optional();
    }

    @Override
    public Modelo salvar(Modelo m) {
        boolean existe = jdbc.sql("select count(*) from contratos.modelo where id = :id").param("id", m.id())
                .query(Long.class).single() > 0;
        if (!existe) {
            jdbc.sql("""
                            insert into contratos.modelo
                                (id, nome, descricao, rascunho, criado_em, criado_por, atualizado_em, atualizado_por, versao)
                            values (:id, :nome, :descricao, :rascunho, :criadoEm, :criadoPor, :atualizadoEm, :atualizadoPor, 0)
                            """)
                    .param("id", m.id())
                    .param("nome", m.nome())
                    .param("descricao", m.descricao())
                    .param("rascunho", m.rascunho())
                    .param("criadoEm", Timestamp.from(m.criadoEm()))
                    .param("criadoPor", m.criadoPor())
                    .param("atualizadoEm", Timestamp.from(m.atualizadoEm()))
                    .param("atualizadoPor", m.atualizadoPor())
                    .update();
        } else {
            int linhas = jdbc.sql("""
                            update contratos.modelo
                               set nome = :nome, descricao = :descricao, rascunho = :rascunho,
                                   atualizado_em = :atualizadoEm, atualizado_por = :atualizadoPor, versao = versao + 1
                             where id = :id and versao = :versao
                            """)
                    .param("id", m.id())
                    .param("versao", m.versao())
                    .param("nome", m.nome())
                    .param("descricao", m.descricao())
                    .param("rascunho", m.rascunho())
                    .param("atualizadoEm", Timestamp.from(m.atualizadoEm()))
                    .param("atualizadoPor", m.atualizadoPor())
                    .update();
            if (linhas == 0) {
                throw new VersaoDesatualizadaException("Modelo", m.id());
            }
        }
        Set<Integer> gravadas = new HashSet<>(jdbc.sql("select numero from contratos.modelo_versao where modelo_id = :id")
                .param("id", m.id()).query(Integer.class).list());
        for (VersaoDoModelo v : m.versoes()) {
            if (!gravadas.contains(v.numero())) {
                jdbc.sql("""
                                insert into contratos.modelo_versao
                                    (id, modelo_id, numero, corpo, referencias, variaveis_manuais, publicada_em, publicada_por)
                                values (:id, :modelo, :numero, :corpo, :referencias, :manuais, :em, :por)
                                """)
                        .param("id", v.id())
                        .param("modelo", m.id())
                        .param("numero", v.numero())
                        .param("corpo", v.corpo())
                        .param("referencias", v.referencias().toArray(String[]::new))
                        .param("manuais", v.variaveisManuais().toArray(String[]::new))
                        .param("em", Timestamp.from(v.publicadaEm()))
                        .param("por", v.publicadaPor())
                        .update();
            }
        }
        return buscar(m.id()).orElseThrow();
    }

    private List<Modelo> carregar(List<Linha> linhas) {
        if (linhas.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<VersaoDoModelo>> versoes = new LinkedHashMap<>();
        linhas.forEach(l -> versoes.put(l.id(), new ArrayList<>()));
        jdbc.sql("select * from contratos.modelo_versao where modelo_id = any(:ids) order by numero")
                .param("ids", versoes.keySet().toArray(UUID[]::new))
                .query(ModeloRepositorioJdbc::versao).list()
                .forEach(v -> versoes.get(v.modeloId()).add(v));
        return linhas.stream()
                .map(l -> Modelo.reconstituir(l.id(), l.nome(), l.descricao(), l.rascunho(), versoes.get(l.id()),
                        l.criadoEm().toInstant(), l.criadoPor(), l.atualizadoEm().toInstant(), l.atualizadoPor(),
                        l.versao()))
                .toList();
    }

    private Linha linha(ResultSet rs, int n) throws SQLException {
        return new Linha(rs.getObject("id", UUID.class), rs.getString("nome"), rs.getString("descricao"),
                rs.getString("rascunho"), rs.getTimestamp("criado_em"), rs.getString("criado_por"),
                rs.getTimestamp("atualizado_em"), rs.getString("atualizado_por"), rs.getLong("versao"));
    }

    private static VersaoDoModelo versao(ResultSet rs, int n) throws SQLException {
        return new VersaoDoModelo(rs.getObject("id", UUID.class), rs.getObject("modelo_id", UUID.class),
                rs.getInt("numero"), rs.getString("corpo"), lista(rs.getArray("referencias")),
                lista(rs.getArray("variaveis_manuais")), rs.getTimestamp("publicada_em").toInstant(),
                rs.getString("publicada_por"));
    }

    static List<String> lista(Array array) throws SQLException {
        return array == null ? List.of() : List.of((String[]) array.getArray());
    }

    private record Linha(UUID id, String nome, String descricao, String rascunho, Timestamp criadoEm,
                         String criadoPor, Timestamp atualizadoEm, String atualizadoPor, long versao) {
    }
}
