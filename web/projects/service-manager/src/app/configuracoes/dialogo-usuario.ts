import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, FormControl, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Observable } from 'rxjs';
import { PapelDoTime, ROTULO_PAPEL_TIME, UsuarioDoTime, mensagemDeErro } from '@performa/shared';

export interface DialogoUsuarioDados {
  usuario: UsuarioDoTime | null;
  papeis: PapelDoTime[];
  /** Grava e devolve o resultado; o diálogo fecha só se der certo. */
  gravar: (dados: { nome: string; email: string; papeis: string[] }) => Observable<unknown>;
}

function algumPapel(g: AbstractControl): ValidationErrors | null {
  return Object.values(g.value as Record<string, boolean>).some(Boolean) ? null : { semPapel: true };
}

/** Novo usuário do time (gera o link de convite) ou edição de nome e papéis. */
@Component({
  selector: 'app-dialogo-usuario',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>{{ dados.usuario ? 'Editar usuário' : 'Novo usuário' }}</h2>
    <form [formGroup]="form" (ngSubmit)="enviar()" novalidate>
      <mat-dialog-content>
        @if (erro()) {
          <p class="alerta" role="alert">{{ erro() }}</p>
        }
        <mat-form-field>
          <mat-label>Nome</mat-label>
          <input matInput formControlName="nome" autocomplete="off" required cdkFocusInitial />
          <mat-error>Informe o nome.</mat-error>
        </mat-form-field>
        <mat-form-field>
          <mat-label>E-mail</mat-label>
          <input matInput formControlName="email" type="email" autocomplete="off" required />
          @if (dados.usuario) {
            <mat-hint>O e-mail é o login e não muda por aqui.</mat-hint>
          }
          <mat-error>Informe um e-mail válido.</mat-error>
        </mat-form-field>
        <fieldset formGroupName="papeis" [attr.aria-invalid]="papeisInvalidos()">
          <legend>Papéis</legend>
          @for (p of dados.papeis; track p.codigo) {
            <mat-checkbox [formControlName]="p.codigo">
              <span class="papel">{{ rotulo(p.codigo) }}</span>
              <span class="descricao">{{ descricao(p) }}</span>
            </mat-checkbox>
          }
          @if (papeisInvalidos()) {
            <p class="erro-campo" role="alert">Escolha pelo menos um papel.</p>
          }
        </fieldset>
        @if (!dados.usuario) {
          <p class="nota">Ao salvar, você recebe um link de convite para mandar à pessoa. Ela cria a própria senha por ele.</p>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="salvando()">{{ dados.usuario ? 'Salvar' : 'Criar e gerar convite' }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    mat-form-field { width: 100%; margin-bottom: 8px; }
    fieldset { border: 0; padding: 0; margin: 8px 0 0; display: grid; gap: 2px; }
    legend { font-weight: 600; margin-bottom: 4px; }
    .papel { font-weight: 600; }
    .descricao { color: var(--ink-2); margin-left: 6px; }
    .erro-campo { color: var(--perigo); margin: 4px 0 0; font-size: .875rem; }
    .nota { color: var(--ink-2); margin: 12px 0 0; }
    .alerta { margin-top: 0; }
  `,
})
export class DialogoUsuario {
  protected readonly dados = inject<DialogoUsuarioDados>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<DialogoUsuario>);
  protected readonly erro = signal<string | null>(null);
  protected readonly salvando = signal(false);
  private readonly tentou = signal(false);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    nome: [this.dados.usuario?.nome ?? '', [Validators.required, Validators.maxLength(200)]],
    email: [{ value: this.dados.usuario?.email ?? '', disabled: !!this.dados.usuario }, [Validators.required, Validators.email]],
    papeis: inject(FormBuilder).group(
      Object.fromEntries(this.dados.papeis.map((p) => [p.codigo, new FormControl(this.dados.usuario?.papeis.includes(p.codigo) ?? false)])),
      { validators: algumPapel },
    ),
  });

  protected rotulo(codigo: string): string {
    return ROTULO_PAPEL_TIME[codigo] ?? codigo;
  }

  /** A descrição do servidor vem como "Rótulo: o que faz"; aqui mostramos só o que faz. */
  protected descricao(p: PapelDoTime): string {
    const i = p.descricao.indexOf(':');
    return i >= 0 ? p.descricao.slice(i + 1).trim() : p.descricao;
  }

  protected papeisInvalidos(): boolean {
    return this.tentou() && this.form.controls.papeis.invalid;
  }

  protected enviar(): void {
    this.tentou.set(true);
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const papeis = Object.entries(v.papeis).filter(([, marcado]) => marcado).map(([codigo]) => codigo);
    this.salvando.set(true);
    this.erro.set(null);
    this.dados.gravar({ nome: v.nome.trim(), email: v.email.trim(), papeis }).subscribe({
      next: (r) => this.ref.close(r),
      error: (e) => {
        this.salvando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível salvar o usuário. Tente de novo.'));
      },
    });
  }
}
