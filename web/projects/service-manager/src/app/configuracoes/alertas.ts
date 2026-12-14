import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import {
  CanalDeAlerta,
  CanalDisponivel,
  DestinoDeAlerta,
  EnvioDeAlerta,
  NOME_DO_CANAL,
  NotificacoesApi,
  RegraDeAlerta,
  STATUS_DO_ENVIO,
  Sessao,
  mensagemDeErro,
  normalizarWhatsapp,
} from '@performa/shared';

/** Um tipo de alerta: ligado ou não, para onde vai e, nos que dependem de prazo, depois de quantos dias. */
@Component({
  selector: 'app-cartao-regra',
  imports: [FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatSlideToggleModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let r = regra();
    <form class="cartao regra" (ngSubmit)="salvar()" novalidate [attr.aria-labelledby]="'regra-' + r.tipo">
      <div class="cabeca">
        <div>
          <h3 [id]="'regra-' + r.tipo">{{ r.nome }}</h3>
          <p class="mudo">{{ r.descricao }}</p>
        </div>
        <mat-slide-toggle [(ngModel)]="ativa" name="ativa" [disabled]="!podeEditar()"
                          [attr.aria-label]="'Ligar ' + r.nome">{{ ativa ? 'Ligado' : 'Desligado' }}</mat-slide-toggle>
      </div>
      @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }

      @if (r.usaDias) {
        <mat-form-field class="dias">
          <mat-label>Avisar a partir de</mat-label>
          <input matInput type="number" min="1" max="90" name="dias" [(ngModel)]="dias" [disabled]="!podeEditar()" />
          <span matTextSuffix>dias</span>
        </mat-form-field>
      }

      <div class="destinos" role="group" [attr.aria-label]="'Destinos de ' + r.nome">
        @for (d of destinos(); track $index) {
          <span class="chip">
            {{ rotulo(d) }}
            @if (podeEditar()) {
              <button type="button" class="tirar" (click)="tirar($index)" [attr.aria-label]="'Tirar ' + rotulo(d)">×</button>
            }
          </span>
        } @empty {
          <span class="mudo">Nenhum destino.</span>
        }
      </div>

      @if (podeEditar()) {
        @if (adicionando()) {
        <div class="novo-destino">
          <mat-form-field>
            <mat-label>Enviar também para</mat-label>
            <mat-select [(ngModel)]="canalNovo" name="canalNovo">
              @for (c of canais(); track c.canal) {
                <mat-option [value]="c.canal">{{ c.nome }}{{ c.integracaoAtiva ? '' : ' (desligado)' }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          @if (exigeNumero()) {
            <mat-form-field>
              <mat-label>Número ou grupo</mat-label>
              <input matInput name="paraNovo" [(ngModel)]="paraNovo" placeholder="55 11 98765-4321" inputmode="tel" />
            </mat-form-field>
          }
          <button mat-stroked-button type="button" (click)="incluir()" [disabled]="!canalNovo">Incluir</button>
        </div>
        }
        <div class="rodape">
          @if (!adicionando()) {
            <button mat-button type="button" (click)="adicionando.set(true)">+ Adicionar destino</button>
          }
          <span class="espaco"></span>
          <button mat-flat-button type="submit" [disabled]="salvando()">Salvar</button>
        </div>
      }
    </form>
  `,
  styles: `
    .regra { padding: 16px 20px; }
    .cabeca { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
    h3 { font-size: 1rem; margin: 0; }
    .mudo { color: var(--ink-2); margin: 2px 0 0; font-size: .875rem; }
    .dias { width: 200px; margin-top: 12px; }
    .destinos { display: flex; flex-wrap: wrap; gap: 6px; margin: 12px 0 4px; align-items: center; }
    .chip { display: inline-flex; align-items: center; gap: 4px; padding: 2px 4px 2px 10px; border-radius: 999px;
      background: var(--bg-alt); border: 1px solid var(--line); font-size: .8125rem; }
    .tirar { border: 0; background: transparent; cursor: pointer; font-size: 1rem; line-height: 1; padding: 2px 6px;
      border-radius: 999px; color: var(--ink-2); }
    .tirar:hover { background: var(--line); }
    .novo-destino { display: flex; flex-wrap: wrap; gap: 8px 12px; align-items: baseline; }
    .novo-destino mat-form-field { width: 230px; }
    .rodape { display: flex; align-items: center; gap: 8px; }
    .espaco { flex: 1; }
  `,
})
export class CartaoRegra {
  readonly regra = input.required<RegraDeAlerta>();
  readonly canais = input.required<CanalDisponivel[]>();
  readonly podeEditar = input(false);
  readonly salva = output<RegraDeAlerta>();
  private readonly api = inject(NotificacoesApi);
  private readonly aviso = inject(MatSnackBar);
  protected readonly erro = signal<string | null>(null);
  protected readonly salvando = signal(false);
  protected readonly destinos = signal<DestinoDeAlerta[]>([]);
  protected readonly adicionando = signal(false);
  protected ativa = false;
  protected dias: number | null = null;
  protected canalNovo: CanalDeAlerta | null = null;
  protected paraNovo = '';

  constructor() {
    effect(() => {
      const r = this.regra();
      this.ativa = r.ativa;
      this.dias = r.dias;
      this.destinos.set(r.destinos);
    });
  }

  protected exigeNumero(): boolean {
    return this.canais().find((c) => c.canal === this.canalNovo)?.exigeDestinatario ?? false;
  }

  protected rotulo(d: DestinoDeAlerta): string {
    return d.descricao ?? (d.para ? `${NOME_DO_CANAL[d.canal]} +${d.para}` : NOME_DO_CANAL[d.canal]);
  }

  protected incluir(): void {
    if (!this.canalNovo) return;
    const para = this.exigeNumero() ? normalizarWhatsapp(this.paraNovo) : '';
    if (this.exigeNumero() && !para.endsWith('@g.us') && (para.length < 12 || para.length > 15)) {
      this.erro.set('Informe o número com DDI e DDD, por exemplo 55 11 98765-4321.');
      return;
    }
    this.erro.set(null);
    if (!this.destinos().some((d) => d.canal === this.canalNovo && d.para === para)) {
      this.destinos.update((l) => [...l, { canal: this.canalNovo!, para }]);
    }
    this.canalNovo = null;
    this.paraNovo = '';
    this.adicionando.set(false);
  }

  protected tirar(i: number): void {
    this.destinos.update((l) => l.filter((_, j) => j !== i));
  }

  protected salvar(): void {
    this.salvando.set(true);
    this.erro.set(null);
    this.api.salvarRegra(this.regra(), { ativa: this.ativa, dias: this.dias, destinos: this.destinos() }).subscribe({
      next: (r) => {
        this.salvando.set(false);
        this.aviso.open(`${r.nome}: ${r.ativa ? 'ligado' : 'desligado'}.`);
        this.salva.emit(r);
      },
      error: (e) => {
        this.salvando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível salvar. Tente de novo.'));
      },
    });
  }
}

/**
 * Configurações > Alertas: canais (com "Enviar teste"), o que dispara cada alerta e o histórico dos envios.
 * As credenciais de cada canal ficam em Integrações.
 */
@Component({
  selector: 'app-alertas',
  imports: [CartaoRegra, DatePipe, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p class="mudo intro">Avisos para o time no Slack, no Teams ou no WhatsApp quando algo acontece com um cliente, e um
      resumo do dia às 8h. As credenciais de cada canal ficam em <a routerLink="/configuracoes/integracoes">Integrações</a>.</p>

    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando alertas"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar os alertas.</p> }
      @default {
        <section class="cartao canais" aria-labelledby="t-canais">
          <h2 id="t-canais">Canais</h2>
          <ul>
            @for (c of canais(); track c.canal) {
              <li>
                <span class="nome">{{ c.nome }}</span>
                <span [class]="c.integracaoAtiva ? 'badge ok' : 'badge'">{{ c.integracaoAtiva ? 'Ligado' : 'Desligado' }}</span>
              </li>
            }
          </ul>
          @if (podeEditar()) {
            <form class="teste" (ngSubmit)="testar()" novalidate>
              <mat-form-field>
                <mat-label>Enviar teste por</mat-label>
                <mat-select [(ngModel)]="canalTeste" name="canalTeste">
                  @for (c of canaisLigados(); track c.canal) { <mat-option [value]="c.canal">{{ c.nome }}</mat-option> }
                </mat-select>
                @if (!canaisLigados().length) { <mat-hint>Ligue um canal em Integrações para testar.</mat-hint> }
              </mat-form-field>
              @if (testeExigeNumero()) {
                <mat-form-field>
                  <mat-label>Para o número ou grupo</mat-label>
                  <input matInput name="paraTeste" [(ngModel)]="paraTeste" placeholder="55 11 98765-4321" inputmode="tel" />
                </mat-form-field>
              }
              <button mat-stroked-button type="submit" [disabled]="!canalTeste || testando()">Enviar teste</button>
            </form>
            @if (resultadoTeste(); as r) {
              <p [class]="r.ok ? 'ok-texto' : 'alerta'" role="status">{{ r.texto }}</p>
            }
          }
        </section>

        <h2 class="secao">Na hora</h2>
        <div class="lista">
          @for (r of naHora(); track r.tipo) {
            <app-cartao-regra [regra]="r" [canais]="canais()" [podeEditar]="podeEditar()" (salva)="atualizar($event)" />
          }
        </div>

        <h2 class="secao">Todo dia às 8h</h2>
        <div class="lista">
          @for (r of diarios(); track r.tipo) {
            <app-cartao-regra [regra]="r" [canais]="canais()" [podeEditar]="podeEditar()" (salva)="atualizar($event)" />
          }
        </div>

        <h2 class="secao">Últimos envios</h2>
        @if (envios(); as lista) {
          @if (lista.length) {
            <div class="tabela-rola">
              <table class="envios">
                <caption class="sr">Últimos envios de alertas e lembretes</caption>
                <thead><tr><th scope="col">Quando</th><th scope="col">Mensagem</th><th scope="col">Para</th><th scope="col">Situação</th><th scope="col"><span class="sr">Ações</span></th></tr></thead>
                <tbody>
                  @for (e of lista; track e.id) {
                    <tr>
                      <td class="quando">{{ e.criadoEm | date: 'dd/MM HH:mm' }}</td>
                      <td><strong>{{ e.titulo }}</strong>@if (e.ultimoErro) { <span class="erro">{{ e.ultimoErro }}</span> }</td>
                      <td>{{ e.destino }}</td>
                      <td>
                        <span [class]="'badge ' + classeStatus(e)">{{ statusEnvio[e.status] }}</span>
                        @if (e.status === 'PENDENTE' && e.tentativas > 0) {
                          <span class="mudo nova">nova tentativa {{ e.proximaTentativa | date: 'HH:mm' }}</span>
                        }
                      </td>
                      <td>
                        @if (e.status === 'FALHOU' && podeEditar()) {
                          <button mat-button type="button" (click)="reenviar(e)">Reenviar</button>
                        }
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          } @else {
            <p class="mudo">Nenhum alerta enviado ainda.</p>
          }
        }
      }
    }
  `,
  styles: `
    .intro { margin: 0 0 16px; max-width: 880px; }
    .mudo { color: var(--ink-2); }
    .canais { max-width: 880px; padding: 16px 20px; }
    .canais h2 { margin: 0 0 8px; }
    .canais ul { list-style: none; margin: 0 0 12px; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 8px 16px; }
    .canais li { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 8px 12px;
      border: 1px solid var(--line); border-radius: 10px; }
    .nome { font-weight: 600; }
    .teste { display: flex; flex-wrap: wrap; gap: 8px 12px; align-items: baseline; }
    .teste mat-form-field { width: 230px; }
    .ok-texto { padding: 12px; border-radius: 10px; background: var(--ok-bg); color: var(--ok); margin: 0; }
    .secao { margin: 24px 0 8px; }
    .lista { display: grid; gap: 12px; max-width: 880px; }
    .tabela-rola { overflow-x: auto; max-width: 1100px; background: #fff; border: 1px solid var(--line); border-radius: var(--radius); }
    .envios { width: 100%; border-collapse: collapse; font-size: .875rem; }
    .envios th, .envios td { text-align: left; padding: 10px 12px; border-bottom: 1px solid var(--line); vertical-align: top; }
    .envios tr:last-child td { border-bottom: 0; }
    .envios th { color: var(--ink-2); font-weight: 600; }
    .quando { white-space: nowrap; }
    .erro { display: block; color: var(--perigo); font-size: .8125rem; margin-top: 2px; }
    .nova { display: block; font-size: .75rem; margin-top: 2px; }
    .badge.falhou { background: var(--perigo-bg); color: var(--perigo); border-color: transparent; }
  `,
})
export class Alertas {
  private readonly api = inject(NotificacoesApi);
  private readonly aviso = inject(MatSnackBar);
  private readonly sessao = inject(Sessao);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly canais = signal<CanalDisponivel[]>([]);
  protected readonly regras = signal<RegraDeAlerta[]>([]);
  protected readonly envios = signal<EnvioDeAlerta[] | null>(null);
  protected readonly testando = signal(false);
  protected readonly resultadoTeste = signal<{ ok: boolean; texto: string } | null>(null);
  protected readonly naHora = computed(() => this.regras().filter((r) => !r.diario));
  protected readonly diarios = computed(() => this.regras().filter((r) => r.diario));
  protected readonly canaisLigados = computed(() => this.canais().filter((c) => c.integracaoAtiva));
  protected readonly podeEditar = computed(() => this.sessao.pode('configuracoes:editar'));
  protected readonly statusEnvio = STATUS_DO_ENVIO;
  protected canalTeste: CanalDeAlerta | null = null;
  protected paraTeste = '';

  constructor() {
    this.api.alertas().subscribe({
      next: (r) => {
        this.canais.set(r.canais);
        this.regras.set(r.regras);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
    this.carregarEnvios();
  }

  protected testeExigeNumero(): boolean {
    return this.canais().find((c) => c.canal === this.canalTeste)?.exigeDestinatario ?? false;
  }

  protected testar(): void {
    if (!this.canalTeste) return;
    const nome = NOME_DO_CANAL[this.canalTeste];
    this.testando.set(true);
    this.resultadoTeste.set(null);
    this.api.testar({ canal: this.canalTeste, para: this.testeExigeNumero() ? normalizarWhatsapp(this.paraTeste) : '' }).subscribe({
      next: () => {
        this.testando.set(false);
        this.resultadoTeste.set({ ok: true, texto: `Teste enviado pelo ${nome}. Confira se a mensagem chegou.` });
      },
      error: (e) => {
        this.testando.set(false);
        this.resultadoTeste.set({ ok: false, texto: mensagemDeErro(e, `O ${nome} não aceitou a mensagem de teste.`) });
      },
    });
  }

  protected atualizar(r: RegraDeAlerta): void {
    this.regras.update((l) => l.map((x) => (x.tipo === r.tipo ? r : x)));
  }

  protected classeStatus(e: EnvioDeAlerta): string {
    return e.status === 'ENVIADO' ? 'ok' : e.status === 'FALHOU' ? 'falhou' : 'alerta-leve';
  }

  protected reenviar(e: EnvioDeAlerta): void {
    this.api.reenviar(e.id).subscribe({
      next: (n) => {
        this.envios.update((l) => l?.map((x) => (x.id === n.id ? n : x)) ?? null);
        this.aviso.open('Voltou para a fila. Sai em até meio minuto.');
      },
      error: (err) => this.aviso.open(mensagemDeErro(err, 'Não foi possível reenviar.')),
    });
  }

  private carregarEnvios(): void {
    this.api.envios(undefined, 30).subscribe({ next: (l) => this.envios.set(l), error: () => this.envios.set([]) });
  }
}
