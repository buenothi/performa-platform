package br.com.performacloud.platform.core.financeiro.internal.dominio;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência das cobranças (receitas a receber). */
public interface CobrancaRepositorio {

    Cobranca salvar(Cobranca cobranca, boolean nova);

    Optional<Cobranca> buscar(UUID id);

    /** Filtros nulos não filtram; {@code de} e {@code ate} são do vencimento. */
    record Filtro(StatusDaCobranca status, UUID empresaId, LocalDate de, LocalDate ate, int limite) {
    }

    /** Do vencimento mais recente para o mais antigo. */
    List<Cobranca> listar(Filtro filtro);

    /** Pendentes e vencidas. */
    List<Cobranca> emAberto();

    Optional<Cobranca> porIdExterno(Gateway gateway, String idExterno);

    /** Já existe cobrança daquele contrato, tipo e competência (inclusive cancelada: não se gera de novo). */
    boolean existe(UUID contratoId, TipoDeCobranca tipo, LocalDate competencia);

    /** Contratos que já tiveram a cobrança de implantação gerada. */
    boolean implantacaoGerada(UUID contratoId);

    Optional<String> clienteNoGateway(UUID empresaId, Gateway gateway);

    void guardarClienteNoGateway(UUID empresaId, Gateway gateway, String idExterno);
}
