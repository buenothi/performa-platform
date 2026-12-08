package br.com.performacloud.platform.core.configuracoes.internal.aplicacao;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.configuracoes.ConfiguracoesDaPerforma;
import br.com.performacloud.platform.core.configuracoes.DadosDaPerforma;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.PerfilDaPerforma;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.PerfilDaPerformaRepositorio;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.ValoresIniciais;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Casos de uso de Configurações. */
@Service
@Transactional
public class ConfiguracoesService implements ConfiguracoesDaPerforma {

    private final PerfilDaPerformaRepositorio repositorio;
    private final ValoresIniciais iniciais;
    private final Clock clock;

    ConfiguracoesService(PerfilDaPerformaRepositorio repositorio, ValoresIniciais iniciais, Clock clock) {
        this.repositorio = repositorio;
        this.iniciais = iniciais;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PerfilDaPerforma perfil() {
        return repositorio.buscar().orElseGet(() -> PerfilDaPerforma.inicial(iniciais.dadosDaPerforma()));
    }

    public PerfilDaPerforma salvarPerfil(long versaoEsperada, PerfilDaPerforma.Dados dados) {
        TenantContext ctx = TenantContext.exigir();
        PerfilDaPerforma atual = perfil();
        PerfilDaPerforma novo = atual.comDados(dados, ctx.usuarioId(), clock.instant()); // valida antes da versão
        if (atual.versao() != versaoEsperada) {
            throw new VersaoDesatualizadaException("Dados da Performa", null);
        }
        return repositorio.salvar(novo);
    }

    @Override
    @Transactional(readOnly = true)
    public DadosDaPerforma dadosDaPerforma() {
        PerfilDaPerforma p = perfil();
        return new DadosDaPerforma(p.razaoSocial(), p.nomeFantasia(), p.cnpj(), p.endereco(), p.email(), p.telefone(),
                p.site());
    }
}
