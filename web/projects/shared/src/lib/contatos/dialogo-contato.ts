import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Observable } from 'rxjs';
import { mensagemDeErro } from '../api';
import { cpfValido, formatarDocumento, formatarTelefone } from '../documento';
import { Contato, DadosContato, PAPEIS, PapelContato, opcoes } from '../modelo';

export interface DialogoContatoDados {
  contato: Contato | null;
  /** Grava e devolve o contato salvo; o diálogo fecha só se der certo. */
  gravar: (dados: DadosContato) => Observable<Contato>;
}

function algumMeioDeContato(g: AbstractControl): ValidationErrors | null {
  const v = g.value as { email?: string; telefone?: string; whatsapp?: string };
  return [v.email, v.telefone, v.whatsapp].some((x) => (x ?? '').trim()) ? null : { semMeioDeContato: true };
}

function cpf(c: AbstractControl): ValidationErrors | null {
  const v = (c.value ?? '').toString().trim();
  return !v || cpfValido(v) ? null : { cpf: true };
}

function telefone(c: AbstractControl): ValidationErrors | null {
  let d = (c.value ?? '').toString().replace(/\D/g, '');
  if (!d) return null;
  if ((d.length === 12 || d.length === 13) && d.startsWith('55')) d = d.slice(2);
  return d.length === 10 || d.length === 11 ? null : { telefone: true };
}

/** Novo contato ou edição, nas duas faces. */
@Component({
  selector: 'pf-dialogo-contato',
  imports: [ReactiveFormsModule, MatButtonModule, MatCheckboxModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>{{ dados.contato ? 'Editar contato' : 'Novo contato' }}</h2>
    <form [formGroup]="form" (ngSubmit)="enviar()" novalidate>
      <mat-dialog-content>
        @if (erro()) {
          <p class="alerta" role="alert">{{ erro() }}</p>
        }
        <mat-form-field>
          <mat-label>Nome</mat-label>
          <input matInput formControlName="nome" autocomplete="name" required cdkFocusInitial />
          <mat-error>Informe o nome.</mat-error>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Cargo</mat-label>
          <input matInput formControlName="cargo" autocomplete="organization-title" />
        </mat-form-field>
        <fieldset formGroupName="papeis">
          <legend>Papéis</legend>
          @for (p of papeis; track p[0]) {
            <mat-checkbox [formControlName]="p[0]">{{ p[1] }}</mat-checkbox>
          }
        </fieldset>
        <mat-form-field>
          <mat-label>E-mail</mat-label>
          <input matInput type="email" formControlName="email" autocomplete="email" />
          <mat-error>E-mail inválido.</mat-error>
        </mat-form-field>
        <div class="dupla">
          <mat-form-field>
            <mat-label>Telefone</mat-label>
            <input matInput type="tel" formControlName="telefone" autocomplete="tel" />
            <mat-error>Use DDD e número.</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>WhatsApp</mat-label>
            <input matInput type="tel" formControlName="whatsapp" />
            <mat-error>Use DDD e número.</mat-error>
          </mat-form-field>
        </div>
        @if (semMeio()) {
          <p class="alerta" role="alert">Informe pelo menos um meio de contato: e-mail, telefone ou WhatsApp.</p>
        }
        <mat-form-field>
          <mat-label>CPF</mat-label>
          <input matInput formControlName="cpf" inputmode="numeric" />
          <mat-hint>Opcional. Necessário para quem assina o contrato.</mat-hint>
          <mat-error>CPF inválido.</mat-error>
        </mat-form-field>

        <mat-checkbox formControlName="consentimentoComunicacao">
          Aceita receber comunicações da Performa por e-mail e WhatsApp
        </mat-checkbox>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">{{ enviando() ? 'Salvando…' : 'Salvar' }}</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    :host { display: flex; flex-direction: column; height: 100%; }
    form { display: flex; flex-direction: column; flex: 1; min-height: 0; }
    mat-dialog-content { display: flex; flex-direction: column; gap: 12px; padding-top: 8px !important; }
    mat-form-field { width: 100%; }
    .dupla { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 12px; }
    fieldset { margin: 0; padding: 8px 12px; border: 1px solid var(--line); border-radius: 10px; }
    legend { padding: 0 4px; font-weight: 600; }
    fieldset mat-checkbox { display: inline-block; min-width: 150px; }
  `,
})
export class DialogoContato {
  protected readonly dados = inject<DialogoContatoDados>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<DialogoContato, Contato>);
  protected readonly papeis = opcoes(PAPEIS);
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly semMeio = signal(false);

  protected readonly form = inject(FormBuilder).group(
    {
      nome: [this.dados.contato?.nome ?? '', [Validators.required, Validators.maxLength(200)]],
      cargo: [this.dados.contato?.cargo ?? '', Validators.maxLength(100)],
      email: [this.dados.contato?.email ?? '', [Validators.email, Validators.maxLength(200)]],
      telefone: [formatarTelefone(this.dados.contato?.telefone), telefone],
      whatsapp: [formatarTelefone(this.dados.contato?.whatsapp), telefone],
      cpf: [this.dados.contato?.cpf ? formatarDocumento(this.dados.contato.cpf) : '', cpf],
      papeis: inject(FormBuilder).group(
        Object.fromEntries(this.papeis.map(([p]) => [p, this.dados.contato?.papeis.includes(p) ?? false])),
      ),
      consentimentoComunicacao: [!!this.dados.contato?.consentimentoComunicacaoEm],
    },
    { validators: algumMeioDeContato },
  );

  protected enviar(): void {
    this.form.markAllAsTouched();
    this.semMeio.set(!!this.form.errors?.['semMeioDeContato']);
    if (this.form.invalid) return;
    const v = this.form.getRawValue();
    const texto = (s: string | null | undefined) => (s ?? '').trim() || null;
    const papeis = Object.entries(v.papeis)
      .filter(([, marcado]) => marcado)
      .map(([p]) => p as PapelContato);
    this.enviando.set(true);
    this.erro.set(null);
    this.dados
      .gravar({
        nome: (v.nome ?? '').trim(),
        cargo: texto(v.cargo),
        email: texto(v.email),
        telefone: texto(v.telefone),
        whatsapp: texto(v.whatsapp),
        cpf: texto(v.cpf),
        papeis,
        consentimentoComunicacao: !!v.consentimentoComunicacao,
      })
      .subscribe({
        next: (c) => this.ref.close(c),
        error: (e) => {
          this.enviando.set(false);
          this.erro.set(mensagemDeErro(e, 'Não foi possível salvar o contato.'));
        },
      });
  }
}
