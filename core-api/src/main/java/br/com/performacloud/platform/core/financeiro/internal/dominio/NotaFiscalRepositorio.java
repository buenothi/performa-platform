package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência das notas fiscais. */
public interface NotaFiscalRepositorio {

    NotaFiscal salvar(NotaFiscal nota, boolean nova);

    Optional<NotaFiscal> buscar(UUID id);

    Optional<NotaFiscal> porIdExterno(Gateway gateway, String idExterno);

    /** A nota que vale para a cobrança (a não cancelada), se houver. */
    Optional<NotaFiscal> daCobranca(UUID cobrancaId);

    /** Notas não canceladas das cobranças, por cobrança. */
    Map<UUID, NotaFiscal> dasCobrancas(Collection<UUID> cobrancaIds);

    record Filtro(StatusDaNota status, UUID empresaId, LocalDate de, LocalDate ate, int limite) {
    }

    /** Das mais novas para as mais antigas (por competência). */
    List<NotaFiscal> listar(Filtro filtro);

    /** Agendadas ou cancelando: a rotina consulta no emissor. */
    List<NotaFiscal> emAndamento();

    /**
     * Cobranças que já deveriam ter nota e não têm (nem em erro): competência a partir de {@code desde}, não
     * canceladas; só as recebidas quando {@code soRecebidas}.
     */
    List<UUID> cobrancasSemNota(LocalDate desde, boolean soRecebidas, int limite);
}
