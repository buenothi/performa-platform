import { ChangeDetectionStrategy, Component, Injectable, inject } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Observable, filter } from 'rxjs';

export interface DialogoMotivoDados {
  titulo: string;
  texto: string;
  rotulo: string;
  confirmar: string;
}

/** Pede o motivo de uma ação que fica registrada no histórico (cancelar ou reabrir contrato, suspender ou encerrar empresa). */
@Component({
  selector: 'pf-dialogo-motivo',
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>{{ d.titulo }}</h2>
    <mat-dialog-content>
      <p>{{ d.texto }}</p>
      <mat-form-field class="campo">
        <mat-label>{{ d.rotulo }}</mat-label>
        <textarea matInput [formControl]="motivo" rows="3" maxlength="1000" cdkFocusInitial required></textarea>
        @if (motivo.touched && motivo.invalid) { <mat-error>Conte o motivo em poucas palavras.</mat-error> }
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" mat-dialog-close>Voltar</button>
      <button mat-flat-button type="button" (click)="confirmar()">{{ d.confirmar }}</button>
    </mat-dialog-actions>
  `,
  styles: `.campo { width: 100%; }`,
})
export class DialogoMotivo {
  protected readonly d = inject<DialogoMotivoDados>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoMotivo, string>>(MatDialogRef);
  protected readonly motivo = new FormControl('', { nonNullable: true, validators: [Validators.required] });

  protected confirmar(): void {
    if (this.motivo.invalid || !this.motivo.value.trim()) {
      this.motivo.markAsTouched();
      this.motivo.setErrors({ required: true });
      return;
    }
    this.ref.close(this.motivo.value.trim());
  }
}

@Injectable({ providedIn: 'root' })
export class PedirMotivo {
  private readonly dialog = inject(MatDialog);

  /** Emite o motivo digitado; nada se a pessoa voltar. */
  abrir(dados: DialogoMotivoDados): Observable<string> {
    return this.dialog
      .open<DialogoMotivo, DialogoMotivoDados, string>(DialogoMotivo, { data: dados, width: '520px', maxWidth: '96vw' })
      .afterClosed()
      .pipe(filter((m): m is string => !!m));
  }
}
