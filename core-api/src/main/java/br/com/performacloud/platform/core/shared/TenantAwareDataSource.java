package br.com.performacloud.platform.core.shared;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Ao entregar uma conexão do pool, grava o tenant atual nas variáveis de sessão do Postgres
 * ({@code app.tenant_id}, {@code app.tenant_type}). As políticas de Row Level Security usam essas
 * variáveis, então mesmo uma consulta sem filtro só enxerga o próprio tenant. Sem contexto, as variáveis
 * ficam vazias e as tabelas protegidas não retornam nada.
 */
class TenantAwareDataSource extends DelegatingDataSource {

    TenantAwareDataSource(DataSource alvo) {
        super(alvo);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return aplicarTenant(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return aplicarTenant(super.getConnection(username, password));
    }

    private static Connection aplicarTenant(Connection connection) throws SQLException {
        TenantContext contexto = TenantContext.atual().orElse(null);
        try (PreparedStatement ps = connection.prepareStatement(
                "select set_config('app.tenant_id', ?, false), set_config('app.tenant_type', ?, false)")) {
            ps.setString(1, contexto == null ? "" : contexto.tenantId().toString());
            ps.setString(2, contexto == null ? "" : contexto.tipo().name());
            ps.execute();
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
        return connection;
    }
}
