import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import {
  DadosTarefa,
  Lead,
  PessoaDoTime,
  TIPOS_DE_TAREFA,
  Tarefa,
  TipoDeTarefa,
  VendasApi,
  mensagemDeErro,
  opcoes,
} from '@performa/shared';

export interface DialogoTarefaDados {
  lead: Pick<Lead, 'id' | 'nome' | 'responsavel'>;
  tarefa: Tarefa | null;
  time: PessoaDoTime[];
  eu: PessoaDoTime | null;
}

const doisDigitos = (n: number) => String(n).padStart(2, '0');
const dataLocal = (d: Date) =>
  `${d.getFullYear()}-${doisDigitos(d.getMonth() + 1)}-${doisDigitos(d.getDate())}`;
const horaLocal = (d: Date) => `${doisDigitos(d.getHours())}:${doisDigitos(d.getMinutes())}`;

/** Atalhos de prazo para o follow-up: o que o time mais usa, sem abrir calendário. */
const ATALHOS: { rotulo: string; dias: number }[] = [
  { rotulo: 'Hoje', dias: 0 },
  { rotulo: 'Amanhã', dias: 1 },
  { rotulo: 'Em 3 dias', dias: 3 },
  { rotulo: 'Em 1 semana', dias: 7 },
];

/** Nova tarefa de prospecção ou follow-up, ou edição de uma em aberto. */
@Component({
  selector: 'app-dialogo-tarefa',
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
    <h2 mat-dialog-title>{{ d.tarefa ? 'Editar tarefa' : 'Nova tarefa' }}</h2>
    <form [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      <mat-dialog-content>
        <p class="lead">
          Lead: <strong>{{ d.lead.nome }}</strong>
        </p>
        @if (erro()) {
          <p class="alerta" role="alert">{{ erro() }}</p>
        }
        <mat-form-field class="campo">
          <mat-label>Tipo</mat-label>
          <mat-select formControlName="tipo" required>
            @for (t of tipos; track t[0]) {
              <mat-option [value]="t[0]">{{ t[1] }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
        <mat-form-field class="campo">
          <mat-label>O que fazer</mat-label>
          <input
            matInput
            formControlName="titulo"
            maxlength="200"
            required
            cdkFocusInitial
            autocomplete="off"
          />
          <mat-hint>Ex.: Ligar para apresentar a proposta</mat-hint>
          <mat-error>Descreva a tarefa.</mat-error>
        </mat-form-field>
        <fieldset>
          <legend>Prazo</legend>
          <div class="atalhos">
            @for (a of atalhos; track a.dias) {
              <button mat-stroked-button type="button" (click)="atalho(a.dias)">
                {{ a.rotulo }}
              </button>
            }
          </div>
          <div class="linha">
            <mat-form-field>
              <mat-label>Data</mat-label>
              <input matInput type="date" formControlName="data" required />
              <mat-error>Informe a data.</mat-error>
            </mat-form-field>
            <mat-form-field>
              <mat-label>Hora</mat-label>
              <input matInput type="time" formControlName="hora" required />
            </mat-form-field>
          </div>
        </fieldset>
        <mat-form-field class="campo">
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
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancelar</button>
        <button mat-flat-button type="submit" [disabled]="enviando()">
          {{ enviando() ? 'Salvando…' : d.tarefa ? 'Salvar' : 'Criar tarefa' }}
        </button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    .lead {
      margin: 0 0 12px;
      color: var(--ink-2);
    }
    .campo {
      width: 100%;
    }
    fieldset {
      border: 0;
      padding: 0;
      margin: 8px 0;
    }
    legend {
      font-weight: 600;
      margin-bottom: 8px;
    }
    .atalhos {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      margin-bottom: 12px;
    }
    .linha {
      display: flex;
      gap: 12px;
      flex-wrap: wrap;
    }
    .linha mat-form-field {
      flex: 1 1 140px;
    }
  `,
})
export class DialogoTarefa {
  protected readonly d = inject<DialogoTarefaDados>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<DialogoTarefa, Tarefa>>(MatDialogRef);
  private readonly api = inject(VendasApi);
  protected readonly tipos = opcoes(TIPOS_DE_TAREFA);
  protected readonly atalhos = ATALHOS;
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);

  private readonly t = this.d.tarefa;
  /** Lead novo sem tarefa: amanhã às 9h é o follow-up mais comum. */
  private readonly vence = this.t ? new Date(this.t.venceEm) : this.diasAFrente(1);
  protected readonly form = inject(FormBuilder).group({
    tipo: [this.t?.tipo ?? ('LIGACAO' as TipoDeTarefa), Validators.required],
    titulo: [this.t?.titulo ?? '', Validators.required],
    data: [dataLocal(this.vence), Validators.required],
    hora: [horaLocal(this.vence), Validators.required],
    responsavelId: [
      this.t
        ? (this.t.responsavel?.id ?? null)
        : (this.d.lead.responsavel?.id ?? this.d.eu?.id ?? null),
    ],
  });

  private diasAFrente(dias: number): Date {
    const d = new Date();
    d.setDate(d.getDate() + dias);
    d.setHours(9, 0, 0, 0);
    return d;
  }

  protected atalho(dias: number): void {
    const d = this.diasAFrente(dias);
    // "Hoje" mantém a hora escolhida se ainda estiver por vir; senão, daqui a uma hora.
    if (dias === 0) {
      const agora = new Date();
      d.setHours(Math.min(agora.getHours() + 1, 23), 0, 0, 0);
    }
    this.form.patchValue({ data: dataLocal(d), hora: horaLocal(d) });
  }

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const vence = new Date(`${v.data}T${v.hora || '09:00'}`);
    const responsavel =
      this.d.time.find((p) => p.id === v.responsavelId) ??
      (v.responsavelId && v.responsavelId === this.t?.responsavel?.id ? this.t.responsavel : null);
    const dados: DadosTarefa = {
      tipo: v.tipo!,
      titulo: v.titulo!.trim(),
      venceEm: vence.toISOString(),
      responsavelId: responsavel?.id ?? null,
      responsavelNome: responsavel?.nome ?? null,
    };
    this.enviando.set(true);
    this.erro.set(null);
    (this.t
      ? this.api.atualizarTarefa(this.t.id, dados)
      : this.api.criarTarefa(this.d.lead.id, dados)
    ).subscribe({
      next: (t) => this.ref.close(t),
      error: (e) => {
        this.enviando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível salvar a tarefa.'));
      },
    });
  }
}
