import { BreakpointObserver } from '@angular/cdk/layout';
import { Injectable, inject, signal } from '@angular/core';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Observable, catchError, filter, map, of, shareReplay, switchMap, tap } from 'rxjs';
import {
  Lead,
  PessoaDoTime,
  PedirMotivo,
  Sessao,
  Tarefa,
  TimeApi,
  VendasApi,
  ESTAGIOS_DO_LEAD,
  EstagioDoLead,
} from '@performa/shared';

import { DialogoConcluir, DialogoConcluirDados } from './dialogo-concluir';
import { DialogoLead, DialogoLeadDados } from './dialogo-lead';
import { DialogoTarefa, DialogoTarefaDados } from './dialogo-tarefa';

/** Diálogos e ações do funil, iguais no quadro, na ficha do lead e na lista de tarefas. */
@Injectable({ providedIn: 'root' })
export class AcoesDeVendas {
  private readonly dialog = inject(MatDialog);
  private readonly aviso = inject(MatSnackBar);
  private readonly telas = inject(BreakpointObserver);
  private readonly sessao = inject(Sessao);
  private readonly api = inject(VendasApi);
  private readonly motivo = inject(PedirMotivo);

  /**
   * Pessoas do time para escolher responsável. Se o Auth Server não responder, fica só quem está logado, para o
   * funil continuar funcionando.
   */
  private readonly time$ = inject(TimeApi)
    .pessoas()
    .pipe(
      catchError(() => of([] as PessoaDoTime[])),
      map((pessoas) => {
        const eu = this.eu();
        const lista = [...pessoas].sort((a, b) =>
          (a.nome ?? '').localeCompare(b.nome ?? '', 'pt-BR'),
        );
        return eu && !lista.some((p) => p.id === eu.id) ? [eu, ...lista] : lista;
      }),
      shareReplay(1),
    );

  readonly time = signal<PessoaDoTime[]>([]);

  constructor() {
    this.time$.subscribe((t) => this.time.set(t));
  }

  eu(): PessoaDoTime | null {
    const me = this.sessao.me();
    return me ? { id: me.usuarioId, nome: me.nome ?? null } : null;
  }

  private tamanho(largura: string): MatDialogConfig {
    return this.telas.isMatched('(max-width: 599.98px)')
      ? { width: '100vw', maxWidth: '100vw', height: '100%', panelClass: 'pf-dialogo-cheio' }
      : { width: largura, maxWidth: '96vw' };
  }

  /** Novo lead (null) ou edição. Emite o lead salvo. */
  editarLead(lead: Lead | null): Observable<Lead> {
    return this.time$.pipe(
      switchMap((time) =>
        this.dialog
          .open<DialogoLead, DialogoLeadDados, Lead>(DialogoLead, {
            ...this.tamanho('640px'),
            data: { lead, time, eu: this.eu() },
          })
          .afterClosed(),
      ),
      filter((l): l is Lead => !!l),
      tap((l) =>
        this.aviso.open(lead ? `${l.nome} atualizado.` : `${l.nome} entrou no funil.`, 'Ok', {
          duration: 4000,
        }),
      ),
    );
  }

  /** Nova tarefa (tarefa null) ou edição. Emite a tarefa salva. */
  editarTarefa(
    lead: Pick<Lead, 'id' | 'nome' | 'responsavel'>,
    tarefa: Tarefa | null,
  ): Observable<Tarefa> {
    return this.time$.pipe(
      switchMap((time) =>
        this.dialog
          .open<DialogoTarefa, DialogoTarefaDados, Tarefa>(DialogoTarefa, {
            ...this.tamanho('520px'),
            data: { lead, tarefa, time, eu: this.eu() },
          })
          .afterClosed(),
      ),
      filter((t): t is Tarefa => !!t),
      tap(() =>
        this.aviso.open(tarefa ? 'Tarefa atualizada.' : 'Tarefa criada.', 'Ok', { duration: 3000 }),
      ),
    );
  }

  /** Pergunta como foi (nota opcional) e conclui. Emite a tarefa concluída. */
  concluir(tarefa: Tarefa): Observable<Tarefa> {
    return this.dialog
      .open<DialogoConcluir, DialogoConcluirDados, Tarefa>(DialogoConcluir, {
        width: '480px',
        maxWidth: '96vw',
        data: { tarefa },
      })
      .afterClosed()
      .pipe(
        filter((t): t is Tarefa => !!t),
        tap(() =>
          this.aviso.open('Tarefa concluída e registrada no histórico do lead.', 'Ok', {
            duration: 4000,
          }),
        ),
      );
  }

  /** Muda o estágio; Perdido pede o motivo antes. Emite o lead salvo. */
  mover(lead: Lead, estagio: EstagioDoLead): Observable<Lead> {
    const motivo$: Observable<string | undefined> =
      estagio === 'PERDIDO'
        ? this.motivo.abrir({
            titulo: `Marcar ${lead.nome} como perdido?`,
            texto: 'O motivo fica no histórico do lead e ajuda a entender o que não funcionou.',
            rotulo: 'Por que o lead foi perdido?',
            confirmar: 'Marcar como perdido',
          })
        : of(undefined);
    return motivo$.pipe(
      switchMap((m) => this.api.mover(lead, estagio, m)),
      tap((l) =>
        this.aviso.open(`${l.nome}: ${ESTAGIOS_DO_LEAD[l.estagio]}.`, 'Ok', { duration: 3000 }),
      ),
    );
  }
}
