import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialog } from '@angular/material/dialog';
import { MatMenuModule } from '@angular/material/menu';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import {
  Cobranca,
  ConfiguracaoFinanceira,
  ConfiguracaoNfse,
  STATUS_NOTA,
  Conta,
  FinanceiroApi,
  PedirMotivo,
  STATUS_COBRANCA,
  Sessao,
  StatusDaCobranca,
  TIPOS_DE_COBRANCA,
  baixarArquivo,
  competencia,
  csv,
  dataBr,
  formatarMoeda,
  mensagemDeErro,
  opcoes,
} from '@performa/shared';

import { DialogoCobranca, DialogoNfse, DialogoReceber, DialogoRegras } from './dialogos-receitas';

/** Receitas: as cobranças (contas a receber), com baixa, cancelamento e envio ao banco. */
@Component({
  selector: 'app-receitas',
  imports: [MatButtonModule, MatChipsModule, MatMenuModule, MatTableModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="barra">
      <mat-chip-listbox aria-label="Filtrar por situação" [value]="status() ?? 'ABERTAS'" (change)="filtrar($event.value)">
        <mat-chip-option value="ABERTAS">Em aberto</mat-chip-option>
        @for (s of todos; track s[0]) { <mat-chip-option [value]="s[0]">{{ s[1] }}</mat-chip-option> }
        <mat-chip-option value="TODAS">Todas</mat-chip-option>
      </mat-chip-listbox>
      <div class="acoes">
        <button mat-stroked-button type="button" (click)="exportar()" [disabled]="lista().length === 0">Baixar CSV</button>
        @if (config(); as c) {
          <button mat-stroked-button type="button" (click)="regras(c)">Regras do faturamento</button>
        }
        @if (nfse(); as n) {
          <button mat-stroked-button type="button" (click)="regrasNfse(n)">Regras da NFS-e</button>
        }
        @if (sessao.pode('financeiro:editar')) {
          <button mat-flat-button type="button" (click)="nova()">Nova cobrança</button>
        }
      </div>
    </div>

    @if (config(); as c) {
      <p class="dica">
        Mensalidades vencem todo dia {{ c.diaVencimento }} e nascem {{ c.antecedenciaDias }} dias antes.
        {{ c.bancoConfigurado ? 'Vão para o Asaas, que avisa o cliente.' : 'Asaas desligado: a baixa é à mão.' }}
        @if (nfse(); as n) {
          {{ n.ativa ? 'A NFS-e sai ' + (n.emitirQuando === 'RECEBIMENTO' ? 'quando a cobrança é paga.' : n.emitirQuando === 'EMISSAO' ? 'quando a cobrança é gerada.' : 'só quando alguém pede.') : 'Emissão automática de NFS-e desligada.' }}
        }
      </p>
    }

    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando cobranças"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar as cobranças.</p> }
      @default {
        @if (lista().length === 0) {
          <div class="cartao vazio"><p>Nenhuma cobrança aqui.</p></div>
        } @else {
          <p class="total">{{ lista().length }} cobrança(s) · {{ moeda(total()) }}</p>
          <div class="cartao tabela">
            <table mat-table [dataSource]="lista()">
              <caption class="sr">Cobranças</caption>
              <ng-container matColumnDef="vencimento">
                <th mat-header-cell *matHeaderCellDef scope="col">Vencimento</th>
                <td mat-cell *matCellDef="let c">{{ data(c.vencimento) }}</td>
              </ng-container>
              <ng-container matColumnDef="cliente">
                <th mat-header-cell *matHeaderCellDef scope="col">Cliente</th>
                <td mat-cell *matCellDef="let c"><a class="nome" [routerLink]="['/empresas', c.empresaId]">{{ c.empresaNome ?? '—' }}</a></td>
              </ng-container>
              <ng-container matColumnDef="descricao">
                <th mat-header-cell *matHeaderCellDef scope="col">Descrição</th>
                <td mat-cell *matCellDef="let c">
                  {{ c.descricao }}
                  <div class="sub">{{ tipos[c.tipo] }} · competência {{ comp(c.competencia) }}@if (c.gateway === 'ASAAS') { · Asaas }</div>
                  @if (c.erroEnvio) { <div class="sub ruim">Não foi ao banco: {{ c.erroEnvio }}</div> }
                  @if (c.nota; as n) {
                    <div class="sub" [class.ruim]="n.status === 'ERRO'">
                      NFS-e @if (n.numero) { nº {{ n.numero }} } · {{ statusNota[n.status] }}
                      @if (n.pdfUrl) { · <a [href]="n.pdfUrl" target="_blank" rel="noopener">PDF</a> }
                      @if (n.erro) { · {{ n.erro }} }
                    </div>
                  }
                </td>
              </ng-container>
              <ng-container matColumnDef="valor">
                <th mat-header-cell *matHeaderCellDef scope="col" class="valor">Valor</th>
                <td mat-cell *matCellDef="let c" class="valor">
                  {{ moeda(c.valor) }}
                  @if (c.valorBaixado > 0 && (c.status === 'PENDENTE' || c.status === 'VENCIDA')) { <div class="sub">falta {{ moeda(c.saldo) }}</div> }
                </td>
              </ng-container>
              <ng-container matColumnDef="status">
                <th mat-header-cell *matHeaderCellDef scope="col">Situação</th>
                <td mat-cell *matCellDef="let c">
                  <span [class]="'badge ' + classe(c)">{{ rotulo[c.status] }}{{ c.diasDeAtraso > 0 && c.status !== 'RECEBIDA' && c.status !== 'CANCELADA' ? ' · ' + c.diasDeAtraso + ' dia(s)' : '' }}</span>
                  @if (c.status === 'RECEBIDA') { <div class="sub">{{ data(c.recebidaEm) }} · {{ moeda(c.valorRecebido) }}</div> }
                </td>
              </ng-container>
              <ng-container matColumnDef="acoes">
                <th mat-header-cell *matHeaderCellDef scope="col"><span class="sr">Ações</span></th>
                <td mat-cell *matCellDef="let c" class="acoes-linha">
                  @if (c.linkPagamento) { <a mat-button [href]="c.linkPagamento" target="_blank" rel="noopener">Fatura</a> }
                  @if (sessao.pode('financeiro:editar') && c.status !== 'CANCELADA') {
                    <button mat-button type="button" [matMenuTriggerFor]="menu" [attr.aria-label]="'Ações da cobrança ' + c.descricao">Ações</button>
                    <mat-menu #menu="matMenu">
                      @if (aberta(c)) {
                        <button mat-menu-item type="button" (click)="receber(c, false)">Registrar recebimento</button>
                        @if (!c.idExterno) {
                          <button mat-menu-item type="button" (click)="receber(c, true)">Receber uma parte</button>
                        }
                        @if (!c.idExterno && c.valorBaixado === 0 && config()?.bancoConfigurado) {
                          <button mat-menu-item type="button" (click)="enviar(c)">{{ c.erroEnvio ? 'Tentar enviar de novo' : 'Enviar ao Asaas' }}</button>
                        }
                        @if (c.diasDeAtraso > 0) {
                          <button mat-menu-item type="button" (click)="perda(c)">Baixar como perda</button>
                        }
                        @if (c.valorBaixado === 0) {
                          <button mat-menu-item type="button" (click)="cancelar(c)">Cancelar cobrança</button>
                        }
                      }
                      @if (c.status === 'RECEBIDA' && !c.idExterno) {
                        <button mat-menu-item type="button" (click)="desfazer(c)">Desfazer recebimento</button>
                      }
                      @if (nfse()?.emissorConfigurado && (!c.nota || c.nota.status === 'ERRO')) {
                        <button mat-menu-item type="button" (click)="emitirNota(c)">{{ c.nota ? 'Emitir a NFS-e de novo' : 'Emitir NFS-e' }}</button>
                      }
                      @if (c.nota && (c.nota.status === 'AUTORIZADA' || c.nota.status === 'AGENDADA' || c.nota.status === 'ERRO')) {
                        <button mat-menu-item type="button" (click)="cancelarNota(c)">Cancelar a NFS-e</button>
                      }
                    </mat-menu>
                  }
                </td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="colunas"></tr>
              <tr mat-row *matRowDef="let c; columns: colunas"></tr>
            </table>
          </div>
        }
      }
    }
  `,
  styles: `
    .barra { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; margin-bottom: 12px; }
    .acoes { display: flex; gap: 8px; flex-wrap: wrap; }
    .dica, .total { color: var(--ink-2); margin: 0 0 12px; }
    .vazio { text-align: center; color: var(--ink-2); }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; }
    .nome { color: var(--ink); font-weight: 600; text-decoration: none; }
    .sub { color: var(--ink-2); font-size: .8125rem; }
    .ruim { color: var(--perigo); }
    .badge.ruim { background: var(--perigo-bg); color: var(--perigo); border-color: transparent; }
    .valor { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
    .acoes-linha { text-align: right; white-space: nowrap; }
  `,
})
export class Receitas {
  private readonly api = inject(FinanceiroApi);
  private readonly dialogo = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly motivo = inject(PedirMotivo);
  protected readonly sessao = inject(Sessao);
  protected readonly lista = signal<Cobranca[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  /** null = em aberto (pendentes e vencidas); 'TODAS' = sem filtro. */
  protected readonly status = signal<StatusDaCobranca | 'TODAS' | null>(null);
  protected readonly config = signal<ConfiguracaoFinanceira | null>(null);
  protected readonly nfse = signal<ConfiguracaoNfse | null>(null);
  protected readonly statusNota: Record<string, string> = STATUS_NOTA;
  private contas: Conta[] = [];
  protected readonly todos = opcoes(STATUS_COBRANCA);
  protected readonly rotulo: Record<string, string> = STATUS_COBRANCA;
  protected readonly tipos = TIPOS_DE_COBRANCA;
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  protected readonly comp = competencia;
  protected readonly colunas = ['vencimento', 'cliente', 'descricao', 'valor', 'status', 'acoes'];
  protected readonly total = computed(() => this.lista().reduce((s, c) => s + c.valor, 0));

  constructor() {
    this.api.configuracao().subscribe((c) => this.config.set(c));
    this.api.configuracaoNfse().subscribe((c) => this.nfse.set(c));
    this.api.contas().subscribe((c) => (this.contas = c));
    this.carregar();
  }

  protected classe(c: Cobranca): string {
    return { PENDENTE: '', VENCIDA: 'ruim', RECEBIDA: 'ok', CANCELADA: '', PERDIDA: 'ruim' }[c.status];
  }

  protected aberta(c: Cobranca): boolean {
    return c.status === 'PENDENTE' || c.status === 'VENCIDA';
  }

  protected regrasNfse(n: ConfiguracaoNfse): void {
    if (!this.sessao.pode('financeiro:configurar')) {
      this.snack.open('Só quem configura o financeiro muda as regras da NFS-e.', 'OK');
      return;
    }
    this.dialogo
      .open(DialogoNfse, { data: n, width: '640px', maxWidth: '96vw' })
      .afterClosed()
      .subscribe((nova) => nova && this.nfse.set(nova));
  }

  protected perda(c: Cobranca): void {
    this.motivo
      .abrir({
        titulo: 'Baixar como perda',
        texto: `${c.descricao} (${formatarMoeda(c.saldo)} em aberto). O saldo sai de Clientes a receber e entra como perda com clientes${c.idExterno ? '; a cobrança é cancelada no Asaas' : ''}. A receita e a nota continuam valendo.`,
        rotulo: 'Motivo',
        confirmar: 'Baixar como perda',
      })
      .subscribe((m) =>
        this.api.baixarComoPerda(c.id, m).subscribe({
          next: () => this.carregar(),
          error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível baixar como perda.'), 'OK'),
        }),
      );
  }

  protected desfazer(c: Cobranca): void {
    this.motivo
      .abrir({
        titulo: 'Desfazer recebimento',
        texto: `${c.descricao}: o lançamento do recebimento é estornado e a cobrança volta a ficar em aberto.`,
        rotulo: 'Motivo',
        confirmar: 'Desfazer',
      })
      .subscribe((m) =>
        this.api.desfazerRecebimento(c.id, m).subscribe({
          next: () => this.carregar(),
          error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível desfazer.'), 'OK'),
        }),
      );
  }

  protected emitirNota(c: Cobranca): void {
    this.api.emitirNota(c.id).subscribe({
      next: (r) => {
        this.snack.open(r.nota?.status === 'ERRO' ? `A NFS-e voltou com erro: ${r.nota.erro}` : 'NFS-e enviada à prefeitura.', 'OK');
        this.carregar();
      },
      error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível emitir a NFS-e.'), 'OK'),
    });
  }

  protected cancelarNota(c: Cobranca): void {
    const n = c.nota!;
    this.motivo
      .abrir({
        titulo: 'Cancelar a NFS-e',
        texto: `NFS-e ${n.numero ? 'nº ' + n.numero + ' ' : ''}de ${c.descricao}. O pedido vai à prefeitura, que confirma depois; a provisão dos tributos é estornada.`,
        rotulo: 'Motivo',
        confirmar: 'Cancelar a nota',
      })
      .subscribe((m) =>
        this.api.cancelarNota(n.id, m).subscribe({
          next: () => this.carregar(),
          error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível cancelar a nota.'), 'OK'),
        }),
      );
  }

  protected filtrar(v: string | null | undefined): void {
    this.status.set(!v || v === 'ABERTAS' ? null : (v as StatusDaCobranca | 'TODAS'));
    this.carregar();
  }

  protected nova(): void {
    this.dialogo
      .open(DialogoCobranca, { data: { contas: this.contas, bancoConfigurado: !!this.config()?.bancoConfigurado }, width: '560px', maxWidth: '96vw' })
      .afterClosed()
      .subscribe((c) => c && this.carregar());
  }

  protected regras(c: ConfiguracaoFinanceira): void {
    if (!this.sessao.pode('financeiro:configurar')) {
      this.snack.open('Só quem configura o financeiro muda as regras.', 'OK');
      return;
    }
    this.dialogo
      .open(DialogoRegras, { data: c, width: '560px', maxWidth: '96vw' })
      .afterClosed()
      .subscribe((nova) => nova && this.config.set(nova));
  }

  protected receber(c: Cobranca, parcial: boolean): void {
    this.dialogo
      .open(DialogoReceber, { data: { cobranca: c, contas: this.contas, parcial }, width: '520px', maxWidth: '96vw' })
      .afterClosed()
      .subscribe((r) => r && this.carregar());
  }

  protected enviar(c: Cobranca): void {
    this.api.enviarAoBanco(c.id).subscribe({
      next: () => {
        this.snack.open('Cobrança enviada ao Asaas.', 'OK');
        this.carregar();
      },
      error: (e) => this.snack.open(mensagemDeErro(e, 'O banco não aceitou a cobrança.'), 'OK'),
    });
  }

  protected cancelar(c: Cobranca): void {
    this.motivo
      .abrir({
        titulo: 'Cancelar cobrança',
        texto: `${c.descricao} (${formatarMoeda(c.valor)}). A receita é estornada no livro${c.idExterno ? ' e a cobrança some do Asaas' : ''}.`,
        rotulo: 'Motivo',
        confirmar: 'Cancelar cobrança',
      })
      .subscribe((m) =>
        this.api.cancelarCobranca(c.id, m).subscribe({
          next: () => this.carregar(),
          error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível cancelar.'), 'OK'),
        }),
      );
  }

  protected exportar(): void {
    baixarArquivo(
      'cobrancas.csv',
      csv(
        ['Vencimento', 'Cliente', 'Contrato', 'Tipo', 'Competência', 'Descrição', 'Valor', 'Situação', 'Recebida em', 'Valor recebido', 'NFS-e'],
        this.lista().map((c) => [
          dataBr(c.vencimento), c.empresaNome, c.contratoNumero, TIPOS_DE_COBRANCA[c.tipo], competencia(c.competencia),
          c.descricao, c.valor, STATUS_COBRANCA[c.status], c.recebidaEm ? dataBr(c.recebidaEm) : null, c.valorRecebido,
          c.nota?.numero ?? null,
        ]),
      ),
    );
  }

  private carregar(): void {
    this.estado.set('carregando');
    const s = this.status();
    this.api.cobrancas({ status: s === 'TODAS' ? null : s }).subscribe({
      next: (l) => {
        this.lista.set(s === null ? l.filter((c) => c.status === 'PENDENTE' || c.status === 'VENCIDA').reverse() : l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
