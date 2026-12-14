import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Tarefa, VendasApi, mensagemDeErro } from '@performa/shared';

export interface DialogoConcluirDados {
  tarefa: Tarefa;
}

/** Conclui a tarefa com uma nota opcional de como foi; a nota vai para o histórico do lead. */
@Component({
  selector: 'app-dialogo-concluir',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Concluir tarefa</h2>
    <mat-dialog-content>
      <p>
        <strong>{{ d.tarefa.titulo }}</strong>
      </p>
      @if (erro()) {
        <p class="alerta" role="alert">{{ erro() }}</p>
      }
      <mat-form-field class="campo">
        <mat-label>Como foi? (opcional)</mat-label>
        <textarea
          matInput
          [formControl]="nota"
          rows="3"
          maxlength="3000"
          cdkFocusInitial
        ></textarea>
        <mat-hint>Ex.: Pediu proposta para 12 usuários</mat-hint>
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" mat-dialog-close>Voltar</button>
      <button mat-flat-button type="button" (click)="concluir()" [disabled]="enviando()">
        {{ enviando() ? 'Concluindo…' : 'Concluir' }}
      </button>
    </mat-dialog-actions>
  `,
  styles: `
    .campo {
      width: 100%;
    }
  `,
})
export class DialogoConcluir {
  protected readonly d = inject<DialogoConcluirDados>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoConcluir, Tarefa>>(MatDialogRef);
  private readonly api = inject(VendasApi);
  protected readonly nota = new FormControl('', { nonNullable: true });
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);

  protected concluir(): void {
    this.enviando.set(true);
    this.api.concluir(this.d.tarefa.id, this.nota.value.trim() || null).subscribe({
      next: (t) => this.ref.close(t),
      error: (e) => {
        this.enviando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível concluir a tarefa.'));
      },
    });
  }
}
