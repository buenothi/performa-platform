import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import {
  ConfiguracaoNfse,
  FinanceiroApi,
  NotaFiscal,
  PedirMotivo,
  STATUS_NOTA,
  Sessao,
  StatusDaNota,
  baixarArquivo,
  competencia,
  csv,
  dataBr,
  formatarMoeda,
  mensagemDeErro,
  opcoes,
} from '@performa/shared';

/** Notas fiscais de serviço (NFS-e) emitidas pelo Asaas: situação na prefeitura, PDF e cancelamento. */
@Component({
  selector: 'app-notas-fiscais',
  imports: [MatButtonModule, MatChipsModule, MatTableModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="barra">
      <mat-chip-listbox aria-label="Filtrar por situação" [value]="status() ?? 'TODAS'" (change)="filtrar($event.value)">
        <mat-chip-option value="TODAS">Todas</mat-chip-option>
        @for (s of todos; track s[0]) { <mat-chip-option [value]="s[0]">{{ s[1] }}</mat-chip-option> }
      </mat-chip-listbox>
      <div class="acoes">
        <button mat-stroked-button type="button" (click)="exportar()" [disabled]="lista().length === 0">Baixar CSV</button>
        @if (sessao.pode('financeiro:editar') && config()?.emissorConfigurado) {
          <button mat-stroked-button type="button" (click)="sincronizar()">Atualizar com a prefeitura</button>
        }
      </div>
    </div>

    @if (config(); as c) {
      <p class="dica">
        @if (!c.emissorConfigurado) {
          O Asaas não está ligado (Configurações > Integrações): nenhuma nota sai até lá.
        } @else if (!c.ativa) {
          Emissão automática desligada: emita pela cobrança, em Receitas. As regras ficam em Receitas > Regras da NFS-e.
        } @else {
          As notas saem {{ c.emitirQuando === 'RECEBIMENTO' ? 'quando a cobrança é paga' : c.emitirQuando === 'EMISSAO' ? 'quando a cobrança é gerada' : 'quando alguém pede' }},
          com o serviço {{ c.servicoMunicipalCodigo ?? c.servicoMunicipalId }} e ISS de {{ c.iss }}%.
        }
      </p>
    }

    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando notas"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar as notas fiscais.</p> }
      @default {
        @if (lista().length === 0) {
          <div class="cartao vazio"><p>Nenhuma nota fiscal aqui.</p></div>
        } @else {
          <p class="total">{{ lista().length }} nota(s) · {{ moeda(total()) }} autorizado</p>
          <div class="cartao tabela">
            <table mat-table [dataSource]="lista()">
              <caption class="sr">Notas fiscais</caption>
              <ng-container matColumnDef="numero">
                <th mat-header-cell *matHeaderCellDef scope="col">Número</th>
                <td mat-cell *matCellDef="let n">
                  {{ n.numero ?? '—' }}
                  @if (n.emitidaEm) { <div class="sub">{{ data(n.emitidaEm) }}</div> }
                </td>
              </ng-container>
              <ng-container matColumnDef="cliente">
                <th mat-header-cell *matHeaderCellDef scope="col">Tomador</th>
                <td mat-cell *matCellDef="let n"><a class="nome" [routerLink]="['/empresas', n.empresaId]">{{ n.empresaNome ?? '—' }}</a></td>
              </ng-container>
              <ng-container matColumnDef="descricao">
                <th mat-header-cell *matHeaderCellDef scope="col">Serviço</th>
                <td mat-cell *matCellDef="let n">
                  {{ n.descricao }}
                  <div class="sub">competência {{ comp(n.competencia) }}</div>
                  @if (n.erro) { <div class="sub ruim">{{ n.erro }}</div> }
                  @if (n.motivoCancelamento) { <div class="sub">Cancelamento: {{ n.motivoCancelamento }}</div> }
                </td>
              </ng-container>
              <ng-container matColumnDef="valor">
                <th mat-header-cell *matHeaderCellDef scope="col" class="valor">Valor</th>
                <td mat-cell *matCellDef="let n" class="valor">{{ moeda(n.valor) }}</td>
              </ng-container>
              <ng-container matColumnDef="status">
                <th mat-header-cell *matHeaderCellDef scope="col">Situação</th>
                <td mat-cell *matCellDef="let n"><span [class]="'badge ' + classe(n.status)">{{ rotulo[n.status] }}</span></td>
              </ng-container>
              <ng-container matColumnDef="acoes">
                <th mat-header-cell *matHeaderCellDef scope="col"><span class="sr">Ações</span></th>
                <td mat-cell *matCellDef="let n" class="acoes-linha">
                  @if (n.pdfUrl) { <a mat-button [href]="n.pdfUrl" target="_blank" rel="noopener">PDF</a> }
                  @if (n.xmlUrl) { <a mat-button [href]="n.xmlUrl" target="_blank" rel="noopener">XML</a> }
                  @if (sessao.pode('financeiro:editar') && (n.status === 'AUTORIZADA' || n.status === 'AGENDADA' || n.status === 'ERRO')) {
                    <button mat-button type="button" (click)="cancelar(n)" [attr.aria-label]="'Cancelar a nota ' + (n.numero ?? '')">Cancelar</button>
                  }
                </td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="colunas"></tr>
              <tr mat-row *matRowDef="let n; columns: colunas"></tr>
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
export class NotasFiscais {
  private readonly api = inject(FinanceiroApi);
  private readonly snack = inject(MatSnackBar);
  private readonly motivo = inject(PedirMotivo);
  protected readonly sessao = inject(Sessao);
  protected readonly lista = signal<NotaFiscal[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly status = signal<StatusDaNota | null>(null);
  protected readonly config = signal<ConfiguracaoNfse | null>(null);
  protected readonly todos = opcoes(STATUS_NOTA);
  protected readonly rotulo: Record<string, string> = STATUS_NOTA;
  protected readonly moeda = formatarMoeda;
  protected readonly data = dataBr;
  protected readonly comp = competencia;
  protected readonly colunas = ['numero', 'cliente', 'descricao', 'valor', 'status', 'acoes'];
  protected readonly total = computed(() =>
    this.lista().filter((n) => n.status === 'AUTORIZADA').reduce((s, n) => s + n.valor, 0),
  );

  constructor() {
    this.api.configuracaoNfse().subscribe((c) => this.config.set(c));
    this.carregar();
  }

  protected classe(s: StatusDaNota): string {
    return { AGENDADA: '', AUTORIZADA: 'ok', ERRO: 'ruim', CANCELANDO: '', CANCELADA: '' }[s];
  }

  protected filtrar(v: string | null | undefined): void {
    this.status.set(!v || v === 'TODAS' ? null : (v as StatusDaNota));
    this.carregar();
  }

  protected sincronizar(): void {
    this.api.sincronizarNotas().subscribe({
      next: () => this.carregar(),
      error: (e) => this.snack.open(mensagemDeErro(e, 'Não foi possível falar com o emissor.'), 'OK'),
    });
  }

  protected cancelar(n: NotaFiscal): void {
    this.motivo
      .abrir({
        titulo: 'Cancelar a NFS-e',
        texto: `NFS-e ${n.numero ? 'nº ' + n.numero + ' ' : ''}de ${n.empresaNome ?? ''} (${formatarMoeda(n.valor)}). O pedido vai à prefeitura, que confirma depois; a provisão dos tributos é estornada. A cobrança não muda.`,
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

  protected exportar(): void {
    baixarArquivo(
      'notas-fiscais.csv',
      csv(
        ['Número', 'Emitida em', 'Tomador', 'Serviço', 'Competência', 'Valor', 'Situação', 'Código de verificação'],
        this.lista().map((n) => [
          n.numero, n.emitidaEm ? dataBr(n.emitidaEm) : null, n.empresaNome, n.descricao, competencia(n.competencia),
          n.valor, STATUS_NOTA[n.status], n.codigoVerificacao,
        ]),
      ),
    );
  }

  private carregar(): void {
    this.estado.set('carregando');
    this.api.notas({ status: this.status() }).subscribe({
      next: (l) => {
        this.lista.set(l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
