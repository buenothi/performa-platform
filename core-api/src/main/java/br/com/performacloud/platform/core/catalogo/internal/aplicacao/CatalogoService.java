package br.com.performacloud.platform.core.catalogo.internal.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.catalogo.CatalogoDeServicos;
import br.com.performacloud.platform.core.catalogo.internal.dominio.CodigoEmUsoException;
import br.com.performacloud.platform.core.catalogo.internal.dominio.Servico;
import br.com.performacloud.platform.core.catalogo.internal.dominio.ServicoNaoEncontradoException;
import br.com.performacloud.platform.core.catalogo.internal.dominio.ServicoRepositorio;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Casos de uso do catálogo de serviços. */
@Service
@Transactional
public class CatalogoService implements CatalogoDeServicos {

    private final ServicoRepositorio repositorio;
    private final Clock clock;

    CatalogoService(ServicoRepositorio repositorio, Clock clock) {
        this.repositorio = repositorio;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Servico> listar(boolean soAtivos) {
        return repositorio.listar(soAtivos);
    }

    @Transactional(readOnly = true)
    public Servico buscar(UUID id) {
        return repositorio.buscar(id).orElseThrow(() -> new ServicoNaoEncontradoException(id));
    }

    public Servico criar(Servico.Dados dados) {
        Instant agora = clock.instant();
        Servico s = new Servico(UUID.randomUUID(), dados, agora, TenantContext.exigir().usuarioId(), 0);
        if (repositorio.codigoEmUso(s.codigo(), null)) {
            throw new CodigoEmUsoException(s.codigo());
        }
        return repositorio.salvar(s, true);
    }

    public Servico atualizar(UUID id, long versaoEsperada, Servico.Dados dados) {
        Servico s = buscar(id);
        s.atualizar(dados, TenantContext.exigir().usuarioId(), clock.instant());
        if (s.versao() != versaoEsperada) {
            throw new VersaoDesatualizadaException("Serviço", id);
        }
        if (repositorio.codigoEmUso(s.codigo(), id)) {
            throw new CodigoEmUsoException(s.codigo());
        }
        return repositorio.salvar(s, false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServicoDoCatalogo> ativos() {
        return repositorio.listar(true).stream()
                .map(s -> new ServicoDoCatalogo(s.id(), s.codigo(), s.nome(), s.descricao(), s.cobranca().name(),
                        s.valorMensal(), s.valorImplantacao()))
                .toList();
    }
}
