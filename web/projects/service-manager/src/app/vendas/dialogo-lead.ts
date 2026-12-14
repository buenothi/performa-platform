import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import {
  CANAIS,
  Canal,
  DadosLead,
  Lead,
  PessoaDoTime,
  VendasApi,
  formatarDocumento,
  formatarTelefone,
  mensagemDeErro,
  opcoes,
} from '@performa/shared';

export interface DialogoLeadDados {
  lead: Lead | null;
  /** Pessoas do time para o responsável; a primeira é quem está logado. */
  time: PessoaDoTime[];
  /** Responsável sugerido para o lead novo (quem está logado). */
  eu: PessoaDoTime | null;
}

/** Novo lead ou edição. Estágio fica fora: muda no funil, arrastando o cartão ou pelo menu. */
@Component({
  selector: 'app-dialogo-lead',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>{{ d.lead ? 'Editar lead' : 'Novo lead' }}</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        @if (erro()) {
          <p class="alerta" role="alert">{{ erro() }}</p>
        }
        <div class="grade">
          <mat-form-field class="inteiro">
            <mat-label>Nome da pessoa</mat-label>
            <input
              matInput
              formControlName="nome"
              autocomplete="off"
              required
              cdkFocusInitial
              maxlength="200"
            />
            <mat-error>Informe o nome.</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Empresa</mat-label>
            <input matInput formControlName="empresa" autocomplete="off" maxlength="200" />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Cargo</mat-label>
            <input matInput formControlName="cargo" autocomplete="off" maxlength="100" />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Canal de origem</mat-label>
            <mat-select formControlName="canal" required>
              @for (c of canais; track c[0]) {
                <mat-option [value]="c[0]">{{ c[1] }}</mat-option>
              }
            </mat-select>
            <mat-error>Escolha por onde o lead chegou.</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Campanha</mat-label>
            <input matInput formControlName="campanha" autocomplete="off" maxlength="150" />
            <mat-hint>Opcional. Ex.: Black Friday LinkedIn</mat-hint>
          </mat-form-field>
          <mat-form-field>
            <mat-label>WhatsApp</mat-label>
            <input matInput formControlName="whatsapp" inputmode="tel" autocomplete="off" />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Telefone</mat-label>
            <input matInput formControlName="telefone" inputmode="tel" autocomplete="off" />
          </mat-form-field>
          <mat-form-field>
            <mat-label>E-mail</mat-label>
            <input matInput formControlName="email" type="email" autocomplete="off" />
            <mat-error>E-mail inválido.</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>CNPJ ou CPF</mat-label>
            <input matInput formControlName="documento" inputmode="numeric" autocomplete="off" />
            <mat-hint>Opcional. Agiliza o cadastro quando virar cliente.</mat-hint>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Valor mensal estimado (R$)</mat-label>
            <input
              matInput
              formControlName="valorEstimado"
              type="number"
              min="0"
              step="0.01"
              inputmode="decimal"
            />
          </mat-form-field>
          <mat-form-field>
            <mat-label>Responsável</mat-label>
            <mat-select formControlName="responsavelId">
              <mat-option [value]="null">Ninguém</mat-option>
              @for (p of d.time; track p.id) {
                <mat-option [value]="p.id"
                  >{{ p.nome ?? 'Sem nome' }}{{ p.id === d.eu?.id ? ' (eu)' : '' }}</mat-option
                >
              }
            </mat-select>
          </mat-form-field>
          <mat-form-field class="inteiro">
            <mat-label>Observações</mat-label>
            <textarea matInput formControlName="observacoes" rows="3" maxlength="2000"></textarea>
            <mat-hint>O que a pessoa procura, dores, número de usuários.</mat-hint>
          </mat-form-field>
        </div>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">
          {{ enviando() ? 'Salvando…' : d.lead ? 'Salvar' : 'Cadastrar lead' }}
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .grade {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 4px 16px;
      padding-top: 4px;
    }
    .inteiro {
      grid-column: 1 / -1;
    }
    @media (max-width: 599.98px) {
      .grade {
        grid-template-columns: 1fr;
      }
    }
  `,
})
export class DialogoLead {
  protected readonly d = inject<DialogoLeadDados>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoLead, Lead>>(MatDialogRef);
  private readonly api = inject(VendasApi);
  protected readonly canais = opcoes(CANAIS);
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);

  private readonly l = this.d.lead;
  protected readonly form = inject(FormBuilder).group({
    nome: [this.l?.nome ?? '', Validators.required],
    empresa: [this.l?.empresa ?? ''],
    cargo: [this.l?.cargo ?? ''],
    canal: [this.l?.canal ?? (null as Canal | null), Validators.required],
    campanha: [this.l?.campanha ?? ''],
    whatsapp: [this.l?.whatsapp ? formatarTelefone(this.l.whatsapp) : ''],
    telefone: [this.l?.telefone ? formatarTelefone(this.l.telefone) : ''],
    email: [this.l?.email ?? '', Validators.email],
    documento: [this.l?.documento ? formatarDocumento(this.l.documento) : ''],
    valorEstimado: [this.l?.valorEstimado ?? (null as number | null)],
    responsavelId: [this.l ? (this.l.responsavel?.id ?? null) : (this.d.eu?.id ?? null)],
    observacoes: [this.l?.observacoes ?? ''],
  });

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const vazio = (x: string | null | undefined) => (x ?? '').trim() || null;
    const responsavel =
      this.d.time.find((p) => p.id === v.responsavelId) ??
      (v.responsavelId && v.responsavelId === this.l?.responsavel?.id ? this.l.responsavel : null);
    const dados: DadosLead = {
      nome: v.nome!.trim(),
      empresa: vazio(v.empresa),
      cargo: vazio(v.cargo),
      canal: v.canal!,
      campanha: vazio(v.campanha),
      whatsapp: vazio(v.whatsapp),
      telefone: vazio(v.telefone),
      email: vazio(v.email),
      documento: vazio(v.documento),
      valorEstimado:
        v.valorEstimado == null || (v.valorEstimado as unknown) === ''
          ? null
          : Number(v.valorEstimado),
      observacoes: vazio(v.observacoes),
      responsavelId: responsavel?.id ?? null,
      responsavelNome: responsavel?.nome ?? null,
    };
    this.enviando.set(true);
    this.erro.set(null);
    (this.l ? this.api.atualizar(this.l, dados) : this.api.criar(dados)).subscribe({
      next: (lead) => this.ref.close(lead),
      error: (e) => {
        this.enviando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível salvar o lead.'));
      },
    });
  }
}
