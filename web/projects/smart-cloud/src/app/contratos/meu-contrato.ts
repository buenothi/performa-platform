import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import {
  Contrato,
  INDICES,
  MeusContratosApi,
  PedirMotivo,
  STATUS_CONTRATO,
  Sessao,
  classeDoStatus,
  formatarMoeda,
  mensagemDeErro,
  Icone,
} from '@performa/shared';

/**
 * Um contrato da própria empresa. Quando está aguardando aceite, quem administra a conta lê o PDF e aceita
 * (o aceite confirma o hash do documento que foi lido) ou recusa com um motivo.
 */
@Component({
  selector: 'app-meu-contrato',
  imports: [Icone, DatePipe, FormsModule, RouterLink, MatButtonModule, MatCheckboxModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav class="trilha" aria-label="Você está em"><a routerLink="/contratos">Contratos</a> / {{ contrato()?.numero }}</nav>
    @if (erro()) {
      <p class="alerta" role="alert">{{ erro() }}</p>
    } @else if (contrato(); as c) {
      <div class="titulo">
        <h1><pf-icone nome="contratos" />Contrato {{ c.numero }}</h1>
        <span [class]="'badge ' + classe(c.status)">{{ status[c.status] }}</span>
      </div>

      <section class="cartao" aria-labelledby="t-resumo">
        <h2 id="t-resumo">Resumo</h2>
        <ul class="itens">
          @for (i of c.itens; track $index) {
            <li>
              <span>{{ i.descricao }} <span class="mudo">× {{ i.quantidade }}</span></span>
              <strong>{{ moeda(i.valorMensal ?? i.quantidade * i.valorUnitario) }}/mês</strong>
            </li>
          }
        </ul>
        <dl>
          <dt>Total mensal</dt><dd>{{ moeda(c.valorMensalTotal) }}</dd>
          @if (c.valorImplantacaoTotal) { <dt>Implantação</dt><dd>{{ moeda(c.valorImplantacaoTotal) }}</dd> }
          <dt>Vigência</dt>
          <dd>{{ c.vigenciaMeses }} meses
            @if (c.vigenciaInicio) { a partir de {{ c.vigenciaInicio | date: 'dd/MM/yyyy' }} }
            {{ c.renovacaoAutomatica ? '(renova automaticamente)' : '' }}</dd>
          <dt>Reajuste</dt><dd>{{ indices[c.indiceReajuste] }}, anual</dd>
          <dt>Aviso prévio</dt><dd>{{ c.avisoPrevioDias }} dias</dd>
        </dl>
        @if (c.documento) {
          <a mat-stroked-button [href]="urlDoPdf(c)" target="_blank" rel="noopener">Abrir o contrato (PDF)</a>
        }
      </section>

      @if (c.status === 'AGUARDANDO_ASSINATURA') {
        <section class="cartao proxima" aria-labelledby="t-aceite">
          <h2 id="t-aceite">Seu aceite</h2>
          @if (podeAceitar()) {
            <p>Leia o contrato completo no PDF antes de aceitar. O aceite fica registrado com data, hora e a versão exata do documento.</p>
            <mat-checkbox [(ngModel)]="concordo">Li o contrato e concordo com os termos</mat-checkbox>
            <div class="acoes">
              <button mat-flat-button type="button" [disabled]="!concordo() || enviando()" (click)="aceitar(c)">Aceitar contrato</button>
              <button mat-button type="button" [disabled]="enviando()" (click)="recusar(c)">Pedir ajustes</button>
            </div>
          } @else {
            <p class="mudo">Quem administra a conta da sua empresa consegue aceitar este contrato.</p>
          }
        </section>
      }

      @if (c.documento?.aceite; as a) {
        <p class="mudo">Aceito em {{ a.em | date: 'dd/MM/yyyy HH:mm' }}.</p>
      }
    } @else {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando contrato"></div>
    }
  `,
  styles: `
    .trilha { margin-bottom: 8px; color: var(--ink-2); }
    .trilha a { color: var(--ink-2); }
    .titulo { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
    .titulo h1 { margin: 0; }
    .cartao { padding: 16px; margin-top: 16px; }
    .proxima { border-color: var(--brand-dark); }
    h2 { margin: 0 0 12px; font-size: 1.05rem; }
    .itens { margin: 0 0 12px; padding: 0; list-style: none; }
    .itens li { display: flex; gap: 12px; justify-content: space-between; padding: 6px 0; border-bottom: 1px solid var(--line, #e5e5e5); }
    dl { display: grid; grid-template-columns: max-content 1fr; gap: 6px 16px; margin: 0 0 16px; }
    dt { color: var(--ink-2); }
    dd { margin: 0; }
    .acoes { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
    .acoes button, .cartao > a { min-height: 44px; }
    .mudo { color: var(--ink-2); }
  `,
})
export class MeuContrato implements OnInit {
  readonly id = input.required<string>();

  private readonly api = inject(MeusContratosApi);
  private readonly sessao = inject(Sessao);
  private readonly motivo = inject(PedirMotivo);
  private readonly aviso = inject(MatSnackBar);

  protected readonly contrato = signal<Contrato | null>(null);
  protected readonly erro = signal<string | null>(null);
  protected readonly enviando = signal(false);
  protected readonly concordo = signal(false);
  protected readonly podeAceitar = computed(() => this.sessao.pode('contratos:aceitar'));
  protected readonly status = STATUS_CONTRATO;
  protected readonly indices = INDICES;
  protected readonly classe = classeDoStatus;
  protected readonly moeda = formatarMoeda;

  ngOnInit(): void {
    this.api.buscar(this.id()).subscribe({
      next: (c) => this.contrato.set(c),
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar o contrato.')),
    });
  }

  protected urlDoPdf(c: Contrato): string {
    return this.api.urlDoPdf(c.id);
  }

  protected aceitar(c: Contrato): void {
    this.enviando.set(true);
    this.api.aceitar(c).subscribe({
      next: (atualizado) => {
        this.enviando.set(false);
        this.contrato.set(atualizado);
        this.aviso.open('Contrato aceito. Obrigado!', 'Ok');
      },
      error: (e) => {
        this.enviando.set(false);
        this.aviso.open(mensagemDeErro(e, 'Não foi possível registrar o aceite. Recarregue a página e tente de novo.'), 'Ok');
      },
    });
  }

  protected recusar(c: Contrato): void {
    this.motivo
      .abrir({
        titulo: 'Pedir ajustes no contrato',
        texto: 'O contrato volta para a Performa, que ajusta e envia de novo para o seu aceite.',
        rotulo: 'O que precisa mudar?',
        confirmar: 'Enviar pedido',
      })
      .subscribe((motivo) => {
        this.enviando.set(true);
        this.api.recusar(c, motivo).subscribe({
          next: (atualizado) => {
            this.enviando.set(false);
            this.contrato.set(atualizado);
            this.aviso.open('Pedido enviado à Performa.', 'Ok');
          },
          error: (e) => {
            this.enviando.set(false);
            this.aviso.open(mensagemDeErro(e, 'Não foi possível enviar o pedido.'), 'Ok');
          },
        });
      });
  }
}
