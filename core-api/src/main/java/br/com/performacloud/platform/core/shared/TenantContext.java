package br.com.performacloud.platform.core.shared;

import java.util.Optional;
import java.util.UUID;

/**
 * Tenant da requisição atual, extraído do JWT ({@code tid}, {@code tenant_type}).
 * Guardado em ThreadLocal pelo {@link TenantContextFilter} e lido pelo {@link TenantAwareDataSource}
 * para ativar o Row Level Security do Postgres.
 */
public record TenantContext(UUID tenantId, TipoTenant tipo, String usuarioId) {

    private static final ThreadLocal<TenantContext> ATUAL = new ThreadLocal<>();

    public static Optional<TenantContext> atual() {
        return Optional.ofNullable(ATUAL.get());
    }

    public static TenantContext exigir() {
        return atual().orElseThrow(() -> new IllegalStateException("Requisição sem contexto de tenant"));
    }

    public boolean operador() {
        return tipo == TipoTenant.OPERADOR;
    }

    /** Executa {@code acao} com este contexto e restaura o anterior (útil em jobs e testes). */
    public <T> T executar(java.util.function.Supplier<T> acao) {
        TenantContext anterior = ATUAL.get();
        ATUAL.set(this);
        try {
            return acao.get();
        } finally {
            if (anterior == null) {
                ATUAL.remove();
            } else {
                ATUAL.set(anterior);
            }
        }
    }

    static void definir(TenantContext contexto) {
        ATUAL.set(contexto);
    }

    static void limpar() {
        ATUAL.remove();
    }
}
