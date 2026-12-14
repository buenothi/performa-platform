import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSnackBar } from '@angular/material/snack-bar';
import { CampoDeIntegracao, Integracao, IntegracoesApi, ROTULO_AMBIENTE, mensagemDeErro } from '@performa/shared';

/** Um cartão por integração. Segredo gravado nunca volta: a tela mostra só que existe e como termina. */
@Component({
  selector: 'app-cartao-integracao',
  imports: [DatePipe, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatSlideToggleModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let i = integracao();
    <form class="cartao" (ngSubmit)="salvar()" novalidate [attr.aria-labelledby]="'int-' + i.tipo">
      <div class="cabeca">
        <div>
          <h2 [id]="'int-' + i.tipo">{{ i.nome }}</h2>
          <p class="mudo">{{ i.descricao }}</p>
        </div>
        <span [class]="i.ativa ? 'badge ok' : 'badge'">{{ i.ativa ? 'Ligada' : (i.configurada ? 'Desligada' : 'Não configurada') }}</span>
      </div>
      @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }

      <div class="grade">
        @if (i.ambientes.length > 1) {
          <mat-form-field>
            <mat-label>Ambiente</mat-label>
            <mat-select [(ngModel)]="ambiente" name="ambiente">
              @for (a of i.ambientes; track a) { <mat-option [value]="a">{{ rotuloAmbiente(a) }}</mat-option> }
            </mat-select>
          </mat-form-field>
        }
        @for (c of i.campos; track c.nome) {
          @if (!c.segredo) {
            <mat-form-field class="largo">
              <mat-label>{{ c.rotulo }}{{ c.obrigatorio ? '' : ' (opcional)' }}</mat-label>
              <input matInput [name]="c.nome" [(ngModel)]="parametros[c.nome]" autocomplete="off" />
              @if (c.dica) { <mat-hint>{{ c.dica }}</mat-hint> }
            </mat-form-field>
          } @else if (c.preenchido && !trocando()[c.nome]) {
            <div class="segredo largo">
              <span class="rotulo">{{ c.rotulo }}</span>
              <span class="gravado">{{ apagar()[c.nome] ? 'Será apagado ao salvar' : 'Gravado' + (c.finalDoValor ? ' · termina em ' + c.finalDoValor : '') }}</span>
              <span class="acoes">
                <button mat-button type="button" (click)="trocar(c)">Trocar</button>
                @if (!c.obrigatorio || !ativa) {
                  <button mat-button type="button" (click)="marcarApagar(c)">{{ apagar()[c.nome] ? 'Manter' : 'Apagar' }}</button>
                }
              </span>
            </div>
          } @else {
            <mat-form-field class="largo">
              <mat-label>{{ c.rotulo }}{{ c.obrigatorio ? '' : ' (opcional)' }}</mat-label>
              <input matInput type="password" [name]="c.nome" [(ngModel)]="segredos[c.nome]" autocomplete="new-password"
                     [disabled]="!cofreDisponivel()" />
              <mat-hint>{{ c.dica ?? 'Fica guardado cifrado e não aparece de novo.' }}</mat-hint>
            </mat-form-field>
          }
        }
      </div>

      <div class="rodape">
        <mat-slide-toggle [(ngModel)]="ativa" name="ativa">Ligada</mat-slide-toggle>
        <span class="espaco"></span>
        @if (i.atualizadoEm) { <span class="mudo data">Salvo em {{ i.atualizadoEm | date: "dd/MM/yyyy 'às' HH:mm" }}</span> }
        <button mat-flat-button type="submit" [disabled]="salvando()">Salvar</button>
      </div>
    </form>
  `,
  styles: `
    .cabeca { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; margin-bottom: 12px; }
    h2 { font-size: 1rem; margin: 0; }
    .mudo { color: var(--ink-2); margin: 2px 0 0; font-size: .875rem; }
    .grade { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 16px; align-items: start; }
    .largo { grid-column: 1 / -1; }
    @media (max-width: 720px) { .grade { grid-template-columns: 1fr; } }
    .segredo { display: flex; flex-wrap: wrap; align-items: center; gap: 4px 12px; padding: 8px 12px; border: 1px solid var(--line);
      border-radius: 10px; background: var(--bg-alt); margin-bottom: 8px; }
    .segredo .rotulo { font-weight: 600; }
    .segredo .gravado { color: var(--ink-2); flex: 1; }
    .rodape { display: flex; align-items: center; gap: 16px; margin-top: 12px; flex-wrap: wrap; }
    .espaco { flex: 1; }
    .data { margin: 0; font-size: .8125rem; }
  `,
})
export class CartaoIntegracao {
  readonly integracao = input.required<Integracao>();
  readonly cofreDisponivel = input(true);
  readonly salva = output<Integracao>();
  private readonly api = inject(IntegracoesApi);
  private readonly aviso = inject(MatSnackBar);
  protected readonly erro = signal<string | null>(null);
  protected readonly salvando = signal(false);
  protected readonly trocando = signal<Record<string, boolean>>({});
  protected readonly apagar = signal<Record<string, boolean>>({});
  protected ativa = false;
  protected ambiente = '';
  protected parametros: Record<string, string> = {};
  protected segredos: Record<string, string> = {};

  constructor() {
    effect(() => {
      const i = this.integracao();
      this.ativa = i.ativa;
      this.ambiente = i.ambiente;
      this.parametros = Object.fromEntries(i.campos.filter((c) => !c.segredo).map((c) => [c.nome, c.valor ?? '']));
      this.segredos = {};
      this.trocando.set({});
      this.apagar.set({});
    });
  }

  protected rotuloAmbiente(a: string): string {
    return ROTULO_AMBIENTE[a] ?? a;
  }

  protected trocar(c: CampoDeIntegracao): void {
    this.trocando.update((t) => ({ ...t, [c.nome]: true }));
    this.apagar.update((t) => ({ ...t, [c.nome]: false }));
  }

  protected marcarApagar(c: CampoDeIntegracao): void {
    this.apagar.update((t) => ({ ...t, [c.nome]: !t[c.nome] }));
  }

  protected salvar(): void {
    const segredos: Record<string, string> = {};
    for (const [nome, valor] of Object.entries(this.segredos)) if (valor?.trim()) segredos[nome] = valor.trim();
    for (const [nome, sim] of Object.entries(this.apagar())) if (sim) segredos[nome] = '';
    this.salvando.set(true);
    this.erro.set(null);
    this.api.salvar(this.integracao(), { ativa: this.ativa, ambiente: this.ambiente, parametros: this.parametros, segredos }).subscribe({
      next: (i) => {
        this.salvando.set(false);
        this.aviso.open(`${i.nome}: configuração salva.`);
        this.salva.emit(i);
      },
      error: (e) => {
        this.salvando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível salvar. Tente de novo.'));
      },
    });
  }
}

/** Configurações > Integrações: credenciais de Asaas, Clicksign, WhatsApp, Slack, Teams e dos destinos de arquivos (S3, Drive, Dropbox). */
@Component({
  selector: 'app-integracoes',
  imports: [CartaoIntegracao],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p class="mudo">Credenciais dos serviços externos. Chaves e tokens ficam guardados cifrados e não aparecem de novo
      depois de salvos; para mudar, use “Trocar”. Uma integração desligada não é usada por nenhuma parte do sistema.</p>
    @if (!cofreDisponivel()) {
      <p class="aviso" role="status">O servidor ainda não tem a chave que cifra os segredos, então não dá para gravar chaves
        e tokens. Peça para configurar <code>PERFORMA_CHAVE_SEGREDOS</code> no arquivo deploy/.env (gerada com
        <code>openssl rand -base64 32</code>) e reiniciar a Core API.</p>
    }
    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando integrações"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar as integrações.</p> }
      @default {
        <div class="lista">
          @for (i of integracoes(); track i.tipo) {
            <app-cartao-integracao [integracao]="i" [cofreDisponivel]="cofreDisponivel()" (salva)="atualizar($event)" />
          }
        </div>
      }
    }
  `,
  styles: `
    .mudo { color: var(--ink-2); margin: 0 0 16px; max-width: 880px; }
    .aviso { padding: 12px; border-radius: 10px; background: var(--atencao-bg); color: var(--atencao); margin: 0 0 16px; max-width: 880px; }
    .lista { display: grid; gap: 16px; max-width: 880px; }
  `,
})
export class Integracoes {
  private readonly api = inject(IntegracoesApi);
  protected readonly integracoes = signal<Integracao[]>([]);
  protected readonly cofreDisponivel = signal(true);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');

  constructor() {
    this.api.listar().subscribe({
      next: (r) => {
        this.cofreDisponivel.set(r.cofreDisponivel);
        // A central de telefonia (PABX) tem seção própria: Configurações > Telefonia.
        this.integracoes.set(r.integracoes.filter((i) => i.tipo !== 'PABX'));
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }

  protected atualizar(i: Integracao): void {
    this.integracoes.update((l) => l.map((x) => (x.tipo === i.tipo ? i : x)));
  }
}
