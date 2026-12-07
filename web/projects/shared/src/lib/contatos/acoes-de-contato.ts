import { BreakpointObserver } from '@angular/cdk/layout';
import { ChangeDetectionStrategy, Component, Injectable, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Observable, filter, map, of, switchMap, tap } from 'rxjs';
import { ContatosApi, mensagemDeErro } from '../api';
import { Contato } from '../modelo';
import { DialogoContato, DialogoContatoDados } from './dialogo-contato';

@Component({
  selector: 'pf-confirma-remocao',
  imports: [MatButtonModule, MatDialogModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Remover {{ contato.nome }}?</h2>
    <mat-dialog-content>
      <p>Os dados pessoais do contato são apagados. O registro fica só para o histórico de contratos.</p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" [mat-dialog-close]="false" cdkFocusInitial>Cancelar</button>
      <button mat-flat-button type="button" [mat-dialog-close]="true">Remover</button>
    </mat-dialog-actions>
  `,
})
export class ConfirmaRemocao {
  protected readonly contato = inject<Contato>(MAT_DIALOG_DATA);
}

/** Abre os diálogos de contato e avisa o resultado. Igual nas duas faces; só muda a {@link ContatosApi}. */
@Injectable({ providedIn: 'root' })
export class AcoesDeContato {
  private readonly dialog = inject(MatDialog);
  private readonly aviso = inject(MatSnackBar);
  private readonly telas = inject(BreakpointObserver);

  /** Novo (contato null) ou edição. Emite o contato salvo, ou nada se cancelar. */
  editar(api: ContatosApi, contato: Contato | null): Observable<Contato> {
    const dados: DialogoContatoDados = {
      contato,
      gravar: (d) => (contato ? api.atualizar(contato, d) : api.criar(d)),
    };
    return this.dialog
      .open<DialogoContato, DialogoContatoDados, Contato>(
        DialogoContato,
        // No celular o formulário ocupa a tela inteira: os papéis (focal, signatário) não ficam escondidos.
        this.telas.isMatched('(max-width: 599.98px)')
          ? { data: dados, width: '100vw', maxWidth: '100vw', height: '100%', panelClass: 'pf-dialogo-cheio' }
          : { data: dados, width: '560px', maxWidth: '96vw' },
      )
      .afterClosed()
      .pipe(
        filter((c): c is Contato => !!c),
        tap((c) => this.aviso.open(contato ? `${c.nome} atualizado.` : `${c.nome} cadastrado.`, 'Ok', { duration: 4000 })),
      );
  }

  /** Confirma e remove. Emite true quando removeu. */
  remover(api: ContatosApi, contato: Contato): Observable<boolean> {
    return this.dialog
      .open<ConfirmaRemocao, Contato, boolean>(ConfirmaRemocao, { data: contato, maxWidth: '96vw' })
      .afterClosed()
      .pipe(
        switchMap((sim) =>
          sim
            ? api.remover(contato).pipe(
                map(() => true),
                tap({
                  next: () => this.aviso.open(`${contato.nome} removido.`, 'Ok', { duration: 4000 }),
                  error: (e) => this.aviso.open(mensagemDeErro(e, 'Não foi possível remover o contato.'), 'Ok'),
                }),
              )
            : of(false),
        ),
      );
  }
}
