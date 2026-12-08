package br.com.performacloud.platform.core.contratos.internal.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.contratos.internal.dominio.CatalogoDeVariaveis;
import br.com.performacloud.platform.core.contratos.internal.dominio.Modelo;
import br.com.performacloud.platform.core.contratos.internal.dominio.ModeloInvalidoException;
import br.com.performacloud.platform.core.contratos.internal.dominio.ModeloNaoEncontradoException;
import br.com.performacloud.platform.core.contratos.internal.dominio.ModeloRepositorio;
import br.com.performacloud.platform.core.contratos.internal.dominio.VersaoDoModelo;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Casos de uso dos modelos de contrato: editar o rascunho, pré-visualizar com dados de exemplo e publicar. */
@Service
@Transactional
public class ModeloService {

    private final ModeloRepositorio repositorio;
    private final MotorDeModelos motor;
    private final Clock clock;

    ModeloService(ModeloRepositorio repositorio, MotorDeModelos motor, Clock clock) {
        this.repositorio = repositorio;
        this.motor = motor;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Modelo> listar() {
        return repositorio.listar();
    }

    @Transactional(readOnly = true)
    public Modelo buscar(UUID id) {
        return repositorio.buscar(id).orElseThrow(() -> new ModeloNaoEncontradoException(id));
    }

    @Transactional(readOnly = true)
    public VersaoDoModelo versao(UUID versaoId) {
        return repositorio.buscarVersao(versaoId).orElseThrow(() -> new ModeloNaoEncontradoException(versaoId));
    }

    public Modelo criar(String nome, String descricao, String corpo) {
        motor.referencias(corpo);
        String usuario = TenantContext.exigir().usuarioId();
        Instant agora = clock.instant();
        return repositorio.salvar(Modelo.novo(UUID.randomUUID(), nome, descricao, corpo, usuario, agora));
    }

    /** Salva o rascunho. Aceita variável desconhecida (o jurídico pode estar no meio da edição); publicar não. */
    public Modelo editar(UUID id, long versaoEsperada, String nome, String descricao, String corpo) {
        Modelo modelo = naVersao(id, versaoEsperada);
        motor.referencias(corpo);
        modelo.editar(nome, descricao, corpo, TenantContext.exigir().usuarioId(), clock.instant());
        return repositorio.salvar(modelo);
    }

    public Modelo publicar(UUID id, long versaoEsperada) {
        Modelo modelo = naVersao(id, versaoEsperada);
        if (!modelo.temRascunho()) {
            throw new IllegalStateException("Não há alterações para publicar");
        }
        Set<String> referencias = motor.referencias(modelo.rascunho());
        modelo.publicar(UUID.randomUUID(), referencias, TenantContext.exigir().usuarioId(), clock.instant());
        return repositorio.salvar(modelo);
    }

    /** Pré-visualização com dados de exemplo; lista os problemas que impediriam publicar. */
    @Transactional(readOnly = true)
    public Previa preVisualizar(String corpo) {
        List<String> problemas = new ArrayList<>();
        Set<String> referencias;
        try {
            referencias = motor.referencias(corpo);
        } catch (ModeloInvalidoException e) {
            return new Previa(null, e.problemas());
        }
        CatalogoDeVariaveis.desconhecidas(referencias)
                .forEach(v -> problemas.add("Variável desconhecida: {{" + v + "}}"));
        var dados = CatalogoDeVariaveis.exemplo();
        referencias.stream().filter(CatalogoDeVariaveis::manual)
                .forEach(r -> CatalogoDeVariaveis.colocar(dados, r,
                        "[" + r.substring(CatalogoDeVariaveis.PREFIXO_MANUAL.length()) + "]"));
        return new Previa(motor.renderizar("Pré-visualização", corpo, dados), problemas);
    }

    private Modelo naVersao(UUID id, long versaoEsperada) {
        Modelo modelo = buscar(id);
        if (modelo.versao() != versaoEsperada) {
            throw new VersaoDesatualizadaException("Modelo", id);
        }
        return modelo;
    }
}
