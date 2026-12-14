package br.com.performacloud.platform.core.notificacoes.internal.aplicacao;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.clientes.Empresas;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Destino;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Lembrete;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.LembreteNaoEncontradoException;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.LembreteRepositorio;
import br.com.performacloud.platform.core.notificacoes.internal.dominio.Mensagem;

/** Lembretes agendados pelo time ("me lembre de ligar para o cliente na quinta às 9h"). */
@Service
@Transactional
public class LembreteService {

    private final LembreteRepositorio lembretes;
    private final FilaDeEnvios fila;
    private final Empresas empresas;
    private final AlertasService alertas;
    private final Clock clock;

    LembreteService(LembreteRepositorio lembretes, FilaDeEnvios fila, Empresas empresas, AlertasService alertas, Clock clock) {
        this.lembretes = lembretes;
        this.fila = fila;
        this.empresas = empresas;
        this.alertas = alertas;
        this.clock = clock;
    }

    public Lembrete criar(UUID empresaId, String texto, Instant quando, Destino destino, String nomeDoUsuario) {
        if (empresaId != null && !empresas.existe(empresaId)) {
            throw new IllegalArgumentException("Empresa não encontrada");
        }
        Lembrete l = Lembrete.novo(empresaId, texto, quando, destino, TenantContext.exigir().usuarioId(), nomeDoUsuario,
                clock.instant());
        lembretes.inserir(l);
        return l;
    }

    @Transactional(readOnly = true)
    public List<Lembrete> listar(UUID empresaId, boolean soAgendados) {
        return lembretes.listar(empresaId, soAgendados, 200);
    }

    public Lembrete cancelar(UUID id) {
        Lembrete l = lembretes.buscar(id).orElseThrow(() -> new LembreteNaoEncontradoException(id));
        l.cancelar();
        lembretes.atualizar(l);
        return l;
    }

    /** Lembretes cuja hora chegou viram envios na fila. */
    public int dispararVencidos() {
        Instant agora = clock.instant();
        List<Lembrete> vencidos = lembretes.vencidos(agora, 100);
        for (Lembrete l : vencidos) {
            String empresa = l.empresaId() == null ? null
                    : empresas.razoesSociais(Set.of(l.empresaId())).get(l.empresaId());
            String titulo = "Lembrete" + (empresa == null ? "" : ": " + empresa);
            String autor = l.criadoPorNome() == null ? "" : "\n(Agendado por " + l.criadoPorNome() + ")";
            String link = l.empresaId() == null ? null : alertas.enderecoManager() + "/empresas/" + l.empresaId();
            fila.enfileirar("LEMBRETE:" + l.id(), "LEMBRETE", List.of(l.destino()), new Mensagem(titulo, l.texto() + autor, link));
            l.disparar(agora);
            lembretes.atualizar(l);
        }
        return vencidos.size();
    }
}
