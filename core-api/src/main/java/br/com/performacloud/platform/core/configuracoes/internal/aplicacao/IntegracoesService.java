package br.com.performacloud.platform.core.configuracoes.internal.aplicacao;

import java.time.Clock;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.configuracoes.Integracoes;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.Cofre;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.Integracao;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.IntegracaoRepositorio;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.TipoIntegracao;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Casos de uso de Configurações &gt; Integrações. */
@Service
@Transactional
public class IntegracoesService implements Integracoes {

    private final IntegracaoRepositorio repositorio;
    private final Cofre cofre;
    private final Clock clock;

    IntegracoesService(IntegracaoRepositorio repositorio, Cofre cofre, Clock clock) {
        this.repositorio = repositorio;
        this.cofre = cofre;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Integracao> todas() {
        return Arrays.stream(TipoIntegracao.values()).map(this::buscar).toList();
    }

    @Transactional(readOnly = true)
    public Integracao buscar(TipoIntegracao tipo) {
        return repositorio.buscar(tipo).orElseGet(() -> Integracao.nova(tipo));
    }

    public Integracao alterar(TipoIntegracao tipo, long versaoEsperada, Integracao.Alteracao alteracao) {
        Integracao atual = buscar(tipo);
        atual.alterar(alteracao, cofre, TenantContext.exigir().usuarioId(), clock.instant());
        if (atual.versao() != versaoEsperada) {
            throw new VersaoDesatualizadaException("Integração " + tipo.nome(), null);
        }
        return repositorio.salvar(atual);
    }

    /** Os 4 últimos caracteres de um segredo, para a pessoa reconhecer qual chave está gravada. */
    @Transactional(readOnly = true)
    public String finalDoSegredo(Integracao i, String campo) {
        String cifrado = i.segredos().get(campo);
        if (cifrado == null || !cofre.disponivel()) {
            return null;
        }
        String v = cofre.decifrar(cifrado, i.contexto(campo));
        return v.length() <= 8 ? null : v.substring(v.length() - 4);
    }

    public boolean cofreDisponivel() {
        return cofre.disponivel();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Credenciais> ativa(String tipo) {
        Integracao i = buscar(TipoIntegracao.de(tipo));
        if (!i.ativa()) {
            return Optional.empty();
        }
        Map<String, String> valores = new HashMap<>(i.parametros());
        i.segredos().forEach((nome, cifrado) -> valores.put(nome, cofre.decifrar(cifrado, i.contexto(nome))));
        return Optional.of(new Credenciais(i.tipo().name(), i.ambiente(), Map.copyOf(valores)));
    }
}
