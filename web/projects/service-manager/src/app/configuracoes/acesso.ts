import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatChipInputEvent, MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { AcessoApi, RegrasDeAcesso, mensagemDeErro } from '@performa/shared';

const DOMINIO = /^([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$/;

/** Configurações > Acesso: validade do link de convite e domínios de e-mail liberados para o time. */
@Component({
  selector: 'app-acesso',
  imports: [DatePipe, FormsModule, MatButtonModule, MatChipsModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (regras(); as r) {
      <form class="cartao" (ngSubmit)="salvar()" novalidate>
        @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }

        <h2>Link de convite</h2>
        <p class="mudo">Por quanto tempo o link que você manda a um usuário novo (ou para trocar a senha) continua valendo.</p>
        <mat-form-field class="curto">
          <mat-label>Validade do link</mat-label>
          <mat-select [(ngModel)]="horas" name="horas">
            @for (o of opcoes(); track o.horas) { <mat-option [value]="o.horas">{{ o.rotulo }}</mat-option> }
          </mat-select>
        </mat-form-field>

        <h2>Domínios de e-mail liberados</h2>
        <p class="mudo">Só e-mails destes domínios podem virar usuário do time. Deixe vazio para aceitar qualquer domínio.
          Quando o login com Microsoft e Google entrar, a mesma lista decide quem pode entrar por eles.</p>
        <mat-form-field class="largo">
          <mat-label>Domínios</mat-label>
          <mat-chip-grid #grade aria-label="Domínios liberados">
            @for (d of dominios(); track d) {
              <mat-chip-row (removed)="remover(d)">
                {{ d }}
                <button matChipRemove type="button" [attr.aria-label]="'Remover ' + d">×</button>
              </mat-chip-row>
            }
            <input placeholder="Novo domínio, ex.: suaempresa.com.br" [matChipInputFor]="grade" [matChipInputAddOnBlur]="true"
                   [matChipInputSeparatorKeyCodes]="separadores" (matChipInputTokenEnd)="adicionar($event)" />
          </mat-chip-grid>
          <mat-hint>Digite o domínio e tecle Enter ou vírgula.</mat-hint>
        </mat-form-field>
        @if (dominioInvalido()) { <p class="erro-campo" role="alert">“{{ dominioInvalido() }}” não parece um domínio.</p> }

        <div class="rodape">
          @if (r.atualizadoEm) { <span class="mudo">Salvo em {{ r.atualizadoEm | date: "dd/MM/yyyy 'às' HH:mm" }}</span> }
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
    form { max-width: 880px; }
    h2 { font-size: 1rem; margin: 0 0 4px; }
    h2:not(:first-of-type) { margin-top: 24px; }
    .mudo { color: var(--ink-2); margin: 0 0 12px; }
    .curto { width: 260px; max-width: 100%; }
    .largo { width: 100%; }
    .erro-campo { color: var(--perigo); margin: 4px 0 0; font-size: .875rem; }
    .rodape { display: flex; align-items: center; justify-content: flex-end; gap: 16px; margin-top: 24px; }
    .rodape .mudo { margin: 0; font-size: .8125rem; }
    button[matChipRemove] { border: 0; background: none; font-size: 1.1rem; cursor: pointer; color: inherit; }
  `,
})
export class Acesso {
  private readonly api = inject(AcessoApi);
  private readonly aviso = inject(MatSnackBar);
  protected readonly regras = signal<RegrasDeAcesso | null>(null);
  protected readonly dominios = signal<string[]>([]);
  protected readonly dominioInvalido = signal<string | null>(null);
  protected readonly erro = signal<string | null>(null);
  protected readonly salvando = signal(false);
  protected readonly separadores = [13, 188, 32];
  protected horas = 72;

  constructor() {
    this.api.buscar().subscribe({
      next: (r) => this.preencher(r),
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar as regras de acesso.')),
    });
  }

  protected opcoes(): { horas: number; rotulo: string }[] {
    const base = [24, 48, 72, 168, 336, 720].map((h) => ({ horas: h, rotulo: h < 168 ? `${h} horas` : `${h / 24} dias` }));
    return base.some((o) => o.horas === this.horas) ? base : [...base, { horas: this.horas, rotulo: `${this.horas} horas` }];
  }

  protected adicionar(e: MatChipInputEvent): void {
    const v = e.value.trim().toLowerCase().replace(/^@/, '');
    e.chipInput.clear();
    if (!v) return;
    if (!DOMINIO.test(v)) {
      this.dominioInvalido.set(v);
      return;
    }
    this.dominioInvalido.set(null);
    if (!this.dominios().includes(v)) this.dominios.update((l) => [...l, v]);
  }

  protected remover(d: string): void {
    this.dominios.update((l) => l.filter((x) => x !== d));
  }

  protected salvar(): void {
    this.salvando.set(true);
    this.erro.set(null);
    this.api.salvar({ validadeConviteHoras: this.horas, dominiosLiberados: this.dominios() }).subscribe({
      next: (r) => {
        this.salvando.set(false);
        this.preencher(r);
        this.aviso.open('Regras de acesso salvas.');
      },
      error: (e) => {
        this.salvando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível salvar. Tente de novo.'));
      },
    });
  }

  private preencher(r: RegrasDeAcesso): void {
    this.regras.set(r);
    this.horas = r.validadeConviteHoras;
    this.dominios.set([...r.dominiosLiberados]);
  }
}
