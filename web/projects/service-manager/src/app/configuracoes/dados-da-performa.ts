import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import {
  ConfiguracoesApi,
  DadosDaPerforma as Dados,
  documentoValido,
  formatarDocumento,
  formatarTelefone,
  mensagemDeErro,
} from '@performa/shared';

function cnpj(c: AbstractControl): ValidationErrors | null {
  const d = (c.value ?? '').toString().replace(/\D/g, '');
  return !d || (d.length === 14 && documentoValido(d)) ? null : { cnpj: true };
}

function telefone(c: AbstractControl): ValidationErrors | null {
  let d = (c.value ?? '').toString().replace(/\D/g, '');
  if (!d) return null;
  if (d.length > 11 && d.startsWith('55')) d = d.slice(2);
  return d.length === 10 || d.length === 11 ? null : { telefone: true };
}

/** Configurações > Dados da Performa: a contratada nos contratos ({{performa.*}} nos modelos). */
@Component({
  selector: 'app-dados-da-performa',
  imports: [DatePipe, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p class="mudo">Estes dados aparecem como <strong>contratada</strong> nos contratos gerados a partir de agora.
      Contratos já gerados não mudam.</p>

    @if (atual(); as a) {
      @if (!a.salvo) {
        <p class="aviso" role="status">Ainda não salvo aqui: estes valores vêm da configuração do servidor. Confira e salve
          para que passem a valer daqui.</p>
      }
      <form class="cartao" [formGroup]="form" (ngSubmit)="salvar(a)" novalidate>
        @if (erro()) {
          <p class="alerta" role="alert">{{ erro() }}</p>
        }
        <div class="grade">
          <mat-form-field class="largo">
            <mat-label>Razão social</mat-label>
            <input matInput formControlName="razaoSocial" required autocomplete="organization" />
            <mat-hint>Variável {{ '{{' }}performa.razao_social{{ '}}' }}</mat-hint>
            <mat-error>Informe a razão social.</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Nome fantasia</mat-label>
            <input matInput formControlName="nomeFantasia" />
          </mat-form-field>
          <mat-form-field>
            <mat-label>CNPJ</mat-label>
            <input matInput formControlName="cnpj" inputmode="numeric" (blur)="formatarCnpj()" />
            <mat-hint>Variável {{ '{{' }}performa.documento{{ '}}' }}</mat-hint>
            <mat-error>CNPJ inválido.</mat-error>
          </mat-form-field>
          <mat-form-field class="largo">
            <mat-label>Endereço completo</mat-label>
            <input matInput formControlName="endereco" autocomplete="street-address" />
            <mat-hint>Em uma linha, como deve sair no contrato. Variável {{ '{{' }}performa.endereco{{ '}}' }}</mat-hint>
          </mat-form-field>
          <mat-form-field>
            <mat-label>E-mail de contato</mat-label>
            <input matInput formControlName="email" type="email" autocomplete="email" />
            <mat-error>E-mail inválido.</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Telefone</mat-label>
            <input matInput formControlName="telefone" type="tel" autocomplete="tel" (blur)="formatarTel()" />
            <mat-error>Use DDD e número.</mat-error>
          </mat-form-field>
          <mat-form-field class="largo">
            <mat-label>Site</mat-label>
            <input matInput formControlName="site" type="url" autocomplete="url" />
          </mat-form-field>
        </div>
        <div class="rodape">
          @if (a.salvo && a.atualizadoEm) {
            <span class="mudo">Salvo em {{ a.atualizadoEm | date: "dd/MM/yyyy 'às' HH:mm" }}</span>
          }
          <button mat-flat-button type="submit" [disabled]="salvando()">Salvar</button>
        </div>
      </form>
    } @else if (erro()) {
      <p class="alerta" role="alert">{{ erro() }}</p>
    } @else {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando"></div>
    }
  `,
  styles: `
    .mudo { color: var(--ink-2); margin: 0 0 16px; }
    .aviso { padding: 12px; border-radius: 10px; background: var(--atencao-bg); color: var(--atencao); margin: 0 0 16px; }
    .grade { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 16px; align-items: start; }
    .largo { grid-column: 1 / -1; }
    @media (max-width: 720px) { .grade { grid-template-columns: 1fr; } }
    .rodape { display: flex; align-items: center; justify-content: flex-end; gap: 16px; margin-top: 16px; }
    .rodape .mudo { margin: 0; font-size: .8125rem; }
    form { max-width: 880px; }
  `,
})
export class DadosDaPerforma {
  private readonly api = inject(ConfiguracoesApi);
  private readonly aviso = inject(MatSnackBar);
  protected readonly atual = signal<Dados | null>(null);
  protected readonly erro = signal<string | null>(null);
  protected readonly salvando = signal(false);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    razaoSocial: ['', [Validators.required, Validators.maxLength(200)]],
    nomeFantasia: ['', Validators.maxLength(200)],
    cnpj: ['', cnpj],
    endereco: ['', Validators.maxLength(400)],
    email: ['', Validators.email],
    telefone: ['', telefone],
    site: ['', Validators.maxLength(200)],
  });

  constructor() {
    this.api.dadosDaPerforma().subscribe({
      next: (d) => this.preencher(d),
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar os dados da Performa.')),
    });
  }

  protected formatarCnpj(): void {
    const c = this.form.controls.cnpj;
    if (c.valid && c.value) c.setValue(formatarDocumento(c.value.replace(/\D/g, '')));
  }

  protected formatarTel(): void {
    const c = this.form.controls.telefone;
    if (c.valid && c.value) c.setValue(formatarTelefone(c.value.replace(/\D/g, '')));
  }

  protected salvar(a: Dados): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const vazio = (s: string) => (s.trim() ? s.trim() : null);
    this.salvando.set(true);
    this.erro.set(null);
    this.api
      .salvarDadosDaPerforma(a.versao, {
        razaoSocial: v.razaoSocial.trim(),
        nomeFantasia: vazio(v.nomeFantasia),
        cnpj: vazio(v.cnpj),
        endereco: vazio(v.endereco),
        email: vazio(v.email),
        telefone: vazio(v.telefone),
        site: vazio(v.site),
      })
      .subscribe({
        next: (d) => {
          this.salvando.set(false);
          this.preencher(d);
          this.aviso.open('Dados da Performa salvos.');
        },
        error: (e) => {
          this.salvando.set(false);
          this.erro.set(mensagemDeErro(e, 'Não foi possível salvar. Tente de novo.'));
        },
      });
  }

  private preencher(d: Dados): void {
    this.atual.set(d);
    this.form.reset({
      razaoSocial: d.razaoSocial ?? '',
      nomeFantasia: d.nomeFantasia ?? '',
      cnpj: d.cnpj ? formatarDocumento(d.cnpj) : '',
      endereco: d.endereco ?? '',
      email: d.email ?? '',
      telefone: d.telefone ? formatarTelefone(d.telefone) : '',
      site: d.site ?? '',
    });
  }
}
