import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatRadioModule } from '@angular/material/radio';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { Armazenamento, ArmazenamentoApi, DestinoDeArquivos, MigracaoDeArquivos, OpcaoDeDestino, mensagemDeErro } from '@performa/shared';

const AJUDA: Record<DestinoDeArquivos, string> = {
  BANCO: 'Dentro do Postgres da plataforma. Bom para começar; pesa no backup quando o volume crescer.',
  S3: 'Bucket S3 da AWS ou compatível (MinIO na VPS, Cloudflare R2, Wasabi). O mais indicado para produção.',
  GOOGLE_DRIVE: 'Uma pasta do Drive, com uma subpasta por empresa. Fácil de consultar pelo time.',
  DROPBOX: 'Uma pasta do Dropbox, com uma subpasta por empresa.',
};

/**
 * Configurações > Armazenamento: escolhe onde os arquivos novos (PDFs de contrato e anexos) ficam guardados e move os
 * que estão em outro destino. As credenciais de cada destino ficam em Configurações > Integrações.
 */
@Component({
  selector: 'app-armazenamento',
  imports: [DatePipe, DecimalPipe, FormsModule, MatButtonModule, MatProgressBarModule, MatRadioModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p class="mudo">Onde ficam os PDFs dos contratos (enviados e aceitos) e, depois, os outros anexos. Trocar o destino
      vale para os arquivos novos; os antigos continuam abrindo de onde estão até você movê-los.</p>

    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando armazenamento"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar o armazenamento.</p> }
      @default {
        @let a = atual()!;
        <form class="cartao" (ngSubmit)="salvar(a)" novalidate aria-labelledby="titulo-destino">
          <h2 id="titulo-destino">Destino dos arquivos novos</h2>
          @if (erro()) { <p class="alerta" role="alert">{{ erro() }}</p> }
          <mat-radio-group class="opcoes" [(ngModel)]="escolhido" name="destino" aria-labelledby="titulo-destino">
            @for (d of a.destinos; track d.destino) {
              <label [class]="'opcao' + (escolhido === d.destino ? ' marcada' : '') + (d.disponivel ? '' : ' indisponivel')">
                <mat-radio-button [value]="d.destino" [disabled]="!d.disponivel" />
                <span class="texto">
                  <span class="nome">{{ d.nome }}
                    @if (d.destino === a.destino) { <span class="badge ok">Em uso</span> }
                  </span>
                  <span class="ajuda">{{ ajuda(d) }}</span>
                  <span class="meta">
                    {{ d.arquivos | number }} {{ d.arquivos === 1 ? 'arquivo' : 'arquivos' }} aqui
                    @if (!d.disponivel) {
                      · <a routerLink="/configuracoes/integracoes">Configure e ligue em Integrações</a>
                    }
                  </span>
                </span>
              </label>
            }
          </mat-radio-group>
          <div class="rodape">
            @if (a.atualizadoEm) { <span class="mudo data">Alterado em {{ a.atualizadoEm | date: "dd/MM/yyyy 'às' HH:mm" }}</span> }
            <span class="espaco"></span>
            @if (escolhido !== 'BANCO') {
              <button mat-button type="button" (click)="testar()" [disabled]="ocupado()">Testar conexão</button>
            }
            <button mat-flat-button type="submit" [disabled]="ocupado() || escolhido === a.destino || a.migracao.emAndamento">
              {{ escolhido === 'BANCO' ? 'Salvar' : 'Testar e salvar' }}
            </button>
          </div>
        </form>

        <section class="cartao" aria-labelledby="titulo-migracao">
          <h2 id="titulo-migracao">Arquivos em outro destino</h2>
          @let m = a.migracao;
          @if (m.emAndamento) {
            <p>Movendo para {{ nomeDe(m.destino) }}: {{ m.movidos | number }} de {{ m.total | number }}
              @if (m.falhas) { ({{ m.falhas }} com falha) }</p>
            <mat-progress-bar mode="determinate" [value]="m.total ? (100 * (m.movidos + m.falhas)) / m.total : 100"
                              aria-label="Progresso da migração" />
          } @else {
            @if (a.foraDoDestino > 0) {
              <p>{{ a.foraDoDestino | number }} {{ a.foraDoDestino === 1 ? 'arquivo está' : 'arquivos estão' }} fora de
                <strong>{{ nomeDe(a.destino) }}</strong>. Mover copia cada um, confere se a cópia é idêntica (hash SHA-256)
                e só então apaga do lugar antigo.</p>
              <button mat-flat-button type="button" (click)="migrar()" [disabled]="ocupado()">
                Mover {{ a.foraDoDestino === 1 ? 'o arquivo' : 'os ' + a.foraDoDestino + ' arquivos' }} para {{ nomeDe(a.destino) }}
              </button>
            } @else {
              <p class="mudo sem-margem">Todos os arquivos estão em {{ nomeDe(a.destino) }}.</p>
            }
            @if (m.terminadaEm) {
              <p [class]="m.falhas ? 'aviso' : 'mudo'" role="status">
                Última migração, em {{ m.terminadaEm | date: "dd/MM/yyyy 'às' HH:mm" }}: {{ resumo(m) }}
              </p>
            }
          }
        </section>
      }
    }
  `,
  styles: `
    .mudo { color: var(--ink-2); margin: 0 0 16px; max-width: 880px; }
    .sem-margem { margin: 0; }
    .cartao { max-width: 880px; margin-bottom: 16px; }
    h2 { font-size: 1rem; margin: 0 0 12px; }
    .opcoes { display: grid; gap: 8px; }
    .opcao { display: flex; gap: 4px; align-items: flex-start; padding: 10px 12px 10px 4px; border: 1px solid var(--line);
      border-radius: 10px; cursor: pointer; }
    .opcao.marcada { border-color: var(--brand-dark); background: var(--brand-claro); }
    .opcao.indisponivel { cursor: default; }
    .opcao.indisponivel .nome, .opcao.indisponivel .ajuda { color: var(--ink-2); }
    .texto { display: flex; flex-direction: column; gap: 2px; padding-top: 10px; }
    .nome { font-weight: 600; display: flex; gap: 8px; align-items: center; }
    .ajuda { font-size: .875rem; }
    .meta { font-size: .8125rem; color: var(--ink-2); }
    .rodape { display: flex; align-items: center; gap: 12px; margin-top: 16px; flex-wrap: wrap; }
    .espaco { flex: 1; }
    .data { margin: 0; font-size: .8125rem; }
    .aviso { padding: 12px; border-radius: 10px; background: var(--atencao-bg); color: var(--atencao); margin: 12px 0 0; }
    mat-progress-bar { margin-top: 8px; }
  `,
})
export class ArmazenamentoDeArquivos {
  private readonly api = inject(ArmazenamentoApi);
  private readonly aviso = inject(MatSnackBar);
  protected readonly atual = signal<Armazenamento | null>(null);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly erro = signal<string | null>(null);
  protected readonly ocupado = signal(false);
  protected escolhido: DestinoDeArquivos = 'BANCO';
  private readonly emAndamento = computed(() => this.atual()?.migracao.emAndamento ?? false);
  private relogio: ReturnType<typeof setInterval> | null = null;

  constructor() {
    this.carregar(true);
    inject(DestroyRef).onDestroy(() => this.pararDeAcompanhar());
  }

  protected ajuda(d: OpcaoDeDestino): string {
    return AJUDA[d.destino];
  }

  protected resumo(m: MigracaoDeArquivos): string {
    const movidos = `${m.movidos} ${m.movidos === 1 ? 'movido' : 'movidos'}`;
    return m.falhas ? `${movidos} e ${m.falhas} com falha. ${m.ultimaFalha ?? ''}`.trim() : `${movidos}.`;
  }

  protected nomeDe(destino: DestinoDeArquivos | null): string {
    return this.atual()?.destinos.find((d) => d.destino === destino)?.nome ?? '';
  }

  protected testar(): void {
    const destino = this.escolhido;
    this.ocupado.set(true);
    this.erro.set(null);
    this.api.testar(destino).subscribe({
      next: () => {
        this.ocupado.set(false);
        this.aviso.open(`${this.nomeDe(destino)}: gravou, leu e apagou um arquivo de teste. Tudo certo.`);
      },
      error: (e) => {
        this.ocupado.set(false);
        this.erro.set(mensagemDeErro(e, 'O teste falhou. Confira as credenciais em Integrações.'));
      },
    });
  }

  protected salvar(a: Armazenamento): void {
    this.ocupado.set(true);
    this.erro.set(null);
    this.api.alterar(a, this.escolhido).subscribe({
      next: (r) => {
        this.ocupado.set(false);
        this.aplicar(r, true);
        this.aviso.open(`Arquivos novos vão para ${this.nomeDe(r.destino)}.`);
      },
      error: (e) => {
        this.ocupado.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível trocar o destino. Tente de novo.'));
      },
    });
  }

  protected migrar(): void {
    this.ocupado.set(true);
    this.erro.set(null);
    this.api.migrar().subscribe({
      next: (m) => {
        this.ocupado.set(false);
        this.atual.update((a) => (a ? { ...a, migracao: m } : a));
        this.acompanhar();
      },
      error: (e) => {
        this.ocupado.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível começar a migração.'));
      },
    });
  }

  private carregar(primeira = false): void {
    this.api.buscar().subscribe({
      next: (a) => {
        this.aplicar(a, primeira);
        this.estado.set('ok');
        if (a.migracao.emAndamento) this.acompanhar();
        else this.pararDeAcompanhar();
      },
      error: () => {
        if (primeira) this.estado.set('erro');
        this.pararDeAcompanhar();
      },
    });
  }

  private aplicar(a: Armazenamento, trocarEscolha: boolean): void {
    this.atual.set(a);
    if (trocarEscolha) this.escolhido = a.destino;
  }

  /** Enquanto a migração roda, atualiza o progresso a cada 1,5 s. */
  private acompanhar(): void {
    if (this.relogio || !this.emAndamento()) return;
    this.relogio = setInterval(() => this.carregar(), 1500);
  }

  private pararDeAcompanhar(): void {
    if (this.relogio) clearInterval(this.relogio);
    this.relogio = null;
  }
}
