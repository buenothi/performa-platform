import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { Ramal, TelefoniaApi, UsuarioDoTime, mensagemDeErro } from '@performa/shared';

export interface DialogoRamalDados {
  usuario: UsuarioDoTime;
  ramal: Ramal | null;
  cofreDisponivel: boolean;
}

/** Resultado: o ramal salvo, {@code 'removido'}, ou nada se cancelou. */
export type ResultadoDialogoRamal = Ramal | 'removido' | undefined;

/** Ramal de uma pessoa do time: número, usuário SIP e senha (cifrada; nunca aparece de novo). */
@Component({
  selector: 'app-dialogo-ramal',
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSlideToggleModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Ramal de {{ dados.usuario.nome }}</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        <p class="mudo">Use o ramal criado para esta pessoa na central (PABX). O softphone do Service Manager entra com estes
          dados, como um telefone de mesa ou um Zoiper.</p>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
        <div class="grade">
          <mat-form-field>
            <mat-label>Ramal</mat-label>
            <input matInput formControlName="numero" inputmode="numeric" autocomplete="off" required cdkFocusInitial />
            <mat-error>Use de 2 a 10 dígitos.</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Usuário SIP (opcional)</mat-label>
            <input matInput formControlName="usuarioSip" autocomplete="off" />
            <mat-hint>Vazio usa o número do ramal</mat-hint>
          </mat-form-field>
          <mat-form-field class="largo">
            <mat-label>Nome na chamada (opcional)</mat-label>
            <input matInput formControlName="nomeExibicao" autocomplete="off" maxlength="60" />
            <mat-hint>Vazio usa o nome da pessoa</mat-hint>
          </mat-form-field>
          <mat-form-field class="largo">
            <mat-label>{{ dados.ramal?.temSenha ? 'Nova senha do ramal (opcional)' : 'Senha do ramal' }}</mat-label>
            <input matInput type="password" formControlName="senha" autocomplete="new-password" />
            <mat-hint>{{ dados.ramal?.temSenha ? 'Gravada. Deixe em branco para manter.' : 'Fica guardada cifrada e não aparece de novo.' }}</mat-hint>
          </mat-form-field>
        </div>
        @if (!dados.cofreDisponivel) {
          <p class="aviso">O servidor está sem a chave de segredos (PERFORMA_CHAVE_SEGREDOS), então a senha não pode ser gravada.</p>
        }
        <mat-slide-toggle formControlName="ativo">Ramal ativo (a pessoa liga e atende pelo Service Manager)</mat-slide-toggle>
      </mat-dialog-content>
      <mat-dialog-actions>
        @if (dados.ramal) {
          <button mat-button type="button" class="perigo" (click)="remover()" [disabled]="salvando()">Tirar ramal</button>
        }
        <span class="espaco"></span>
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="salvando()">Salvar</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .mudo { color: var(--ink-2); margin: 0 0 12px; }
    .grade { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 4px 16px; }
    .largo { grid-column: 1 / -1; }
    @media (max-width: 599.98px) { .grade { grid-template-columns: 1fr; } }
    .aviso { padding: 10px 12px; border-radius: 10px; background: var(--atencao-bg); color: var(--atencao); }
    mat-slide-toggle { display: block; margin-top: 8px; }
    .espaco { flex: 1; }
    .perigo { color: var(--perigo); }
  `,
})
export class DialogoRamal {
  protected readonly dados = inject<DialogoRamalDados>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoRamal, ResultadoDialogoRamal>>(MatDialogRef);
  private readonly api = inject(TelefoniaApi);
  protected readonly erro = signal<string | null>(null);
  protected readonly salvando = signal(false);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    numero: [this.dados.ramal?.numero ?? '', [Validators.required, Validators.pattern(/^\d{2,10}$/)]],
    usuarioSip: [this.dados.ramal && this.dados.ramal.usuarioSip !== this.dados.ramal.numero ? this.dados.ramal.usuarioSip : ''],
    nomeExibicao: [this.dados.ramal?.nomeExibicao ?? ''],
    senha: [''],
    ativo: [this.dados.ramal?.ativo ?? true],
  });

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    if (v.ativo && !v.senha && !this.dados.ramal?.temSenha) {
      this.erro.set('Informe a senha do ramal para ativá-lo.');
      return;
    }
    this.salvando.set(true);
    this.erro.set(null);
    this.api.salvar(this.dados.usuario.id, this.dados.ramal, v).subscribe({
      next: (r) => this.ref.close(r),
      error: (e) => {
        this.salvando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível salvar o ramal.'));
      },
    });
  }

  protected remover(): void {
    this.salvando.set(true);
    this.api.remover(this.dados.usuario.id).subscribe({
      next: () => this.ref.close('removido'),
      error: (e) => {
        this.salvando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível tirar o ramal.'));
      },
    });
  }
}
