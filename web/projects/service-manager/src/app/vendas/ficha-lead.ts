import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import {
  CANAIS,
  ESTAGIOS_DO_LEAD,
  EstagioDoLead,
  FUNIL,
  INTERACOES_MANUAIS,
  Interacao,
  Lead,
  Sessao,
  TIPOS_DE_INTERACAO,
  TIPOS_DE_TAREFA,
  Tarefa,
  TipoDeInteracao,
  Trilha,
  VendasApi,
  diasDesde,
  formatarDocumento,
  formatarMoeda,
  formatarTelefone,
  mensagemDeErro,
  prazo,
  TopoFixo,
} from '@performa/shared';

import { AcoesDeVendas } from './acoes-de-vendas';
import { ICONE_CONCLUIR } from './tarefas';

/** Ficha do lead: dados, estágio, tarefas de follow-up e a linha do tempo do relacionamento. */
@Component({
  selector: 'app-ficha-lead',
  imports: [
    TopoFixo,
    DatePipe,
    RouterLink,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatMenuModule,
    MatSelectModule,
    Trilha,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <pf-trilha
      [itens]="[{ rotulo: 'Vendas', rota: '/vendas' }, { rotulo: lead()?.nome ?? 'Lead' }]"
    />
    @switch (estado()) {
      @case ('carregando') {
        <div class="esqueleto" aria-busy="true" aria-label="Carregando o lead"></div>
      }
      @case ('erro') {
        <p class="alerta" role="alert">Não foi possível carregar o lead.</p>
      }
      @default {
        @if (lead(); as l) {
          <div class="cabecalho" pfTopoFixo>
            <div>
              <h1>{{ l.nome }}</h1>
              <p class="sub">
                @if (l.empresa) {
                  {{ l.empresa }} ·
                }
                <span class="badge" [class.ok]="l.estagio === 'GANHO'">{{
                  estagios[l.estagio]
                }}</span>
                há {{ dias() }} {{ dias() === 1 ? 'dia' : 'dias' }} no estágio
              </p>
            </div>
            <div class="acoes">
              @if (l.empresaId) {
                <a mat-flat-button [routerLink]="['/empresas', l.empresaId]">Abrir a empresa</a>
              } @else if (podeEditar) {
                @if (l.estagio !== 'PERDIDO' && podeCadastrarEmpresa) {
                  <a mat-flat-button routerLink="/empresas/nova" [queryParams]="{ lead: l.id }"
                    >Converter em empresa</a
                  >
                }
                <button mat-stroked-button type="button" [matMenuTriggerFor]="menuEstagio">
                  Mudar estágio
                </button>
                <mat-menu #menuEstagio="matMenu">
                  @for (e of funil; track e) {
                    @if (e !== l.estagio) {
                      <button mat-menu-item type="button" (click)="mover(e)">
                        {{ estagios[e] }}
                      </button>
                    }
                  }
                </mat-menu>
                <button mat-stroked-button type="button" (click)="editar()">Editar</button>
              }
            </div>
          </div>

          @if (l.estagio === 'PERDIDO' && l.motivoPerda) {
            <p class="aviso-perda" role="note">
              <strong>Motivo da perda:</strong> {{ l.motivoPerda }}
            </p>
          }

          <div class="grade">
            <section class="cartao dados" aria-labelledby="t-dados">
              <h2 id="t-dados">Dados</h2>
              <dl>
                <div>
                  <dt>Canal</dt>
                  <dd>
                    {{ canais[l.canal] }}
                    @if (l.capturado) {
                      <span class="badge">captura automática</span>
                    }
                  </dd>
                </div>
                @if (l.campanha) {
                  <div>
                    <dt>Campanha</dt>
                    <dd>{{ l.campanha }}</dd>
                  </div>
                }
                @if (l.origem; as o) {
                  <div>
                    <dt>Origem do link</dt>
                    <dd class="origem">
                      @if (o.utmSource) {
                        <span class="badge" title="utm_source">{{ o.utmSource }}</span>
                      }
                      @if (o.utmMedium) {
                        <span class="badge" title="utm_medium">{{ o.utmMedium }}</span>
                      }
                      @if (o.utmContent) {
                        <span class="badge" title="utm_content">{{ o.utmContent }}</span>
                      }
                    </dd>
                  </div>
                }
                <div>
                  <dt>Responsável</dt>
                  <dd>{{ l.responsavel?.nome ?? 'Ninguém' }}</dd>
                </div>
                <div>
                  <dt>Valor mensal estimado</dt>
                  <dd>{{ moeda(l.valorEstimado) }}</dd>
                </div>
                @if (l.cargo) {
                  <div>
                    <dt>Cargo</dt>
                    <dd>{{ l.cargo }}</dd>
                  </div>
                }
                @if (l.whatsapp) {
                  <div>
                    <dt>WhatsApp</dt>
                    <dd>
                      <a
                        [href]="'https://wa.me/' + whatsappComDdi(l.whatsapp)"
                        target="_blank"
                        rel="noopener"
                        >{{ telefone(l.whatsapp) }}</a
                      >
                    </dd>
                  </div>
                }
                @if (l.telefone) {
                  <div>
                    <dt>Telefone</dt>
                    <dd>
                      <a [href]="'tel:' + l.telefone">{{ telefone(l.telefone) }}</a>
                    </dd>
                  </div>
                }
                @if (l.email) {
                  <div>
                    <dt>E-mail</dt>
                    <dd>
                      <a [href]="'mailto:' + l.email">{{ l.email }}</a>
                    </dd>
                  </div>
                }
                @if (l.documento) {
                  <div>
                    <dt>CNPJ ou CPF</dt>
                    <dd>{{ documento(l.documento) }}</dd>
                  </div>
                }
                <div>
                  <dt>Entrou no funil</dt>
                  <dd>{{ l.criadoEm | date: 'dd/MM/yyyy' }}</dd>
                </div>
              </dl>
              @if (l.observacoes) {
                <h3>Observações</h3>
                <p class="obs">{{ l.observacoes }}</p>
              }
            </section>

            <div class="coluna">
              <section class="cartao" aria-labelledby="t-tarefas">
                <div class="topo">
                  <h2 id="t-tarefas">Tarefas</h2>
                  @if (podeEditar && !l.empresaId) {
                    <button mat-stroked-button type="button" (click)="novaTarefa()">
                      Nova tarefa
                    </button>
                  }
                </div>
                @if (abertas().length === 0) {
                  <p class="vazio">
                    Nenhuma tarefa em aberto.
                    @if (
                      podeEditar && !l.empresaId && l.estagio !== 'PERDIDO' && l.estagio !== 'GANHO'
                    ) {
                      Agende o próximo contato para o lead não esfriar.
                    }
                  </p>
                }
                <ul class="tarefas">
                  @for (t of abertas(); track t.id) {
                    <li>
                      @if (podeEditar) {
                        <button
                          mat-icon-button
                          type="button"
                          class="concluir"
                          (click)="concluir(t)"
                          [attr.aria-label]="'Concluir: ' + t.titulo"
                        >
                          <svg viewBox="0 -960 960 960" aria-hidden="true">
                            <path fill="currentColor" [attr.d]="iconeConcluir" />
                          </svg>
                        </button>
                      }
                      <div class="texto">
                        <span class="titulo">{{ t.titulo }}</span>
                        <span class="meta">
                          {{ tiposTarefa[t.tipo] }} ·
                          @switch (situacao(t)) {
                            @case ('ATRASADA') {
                              <span class="badge alerta">Atrasada</span>
                            }
                            @case ('HOJE') {
                              <span class="badge alerta-leve">Hoje</span>
                            }
                          }
                          {{ t.venceEm | date: 'dd/MM HH:mm' }} ·
                          {{ t.responsavel?.nome ?? 'Sem responsável' }}
                        </span>
                      </div>
                      @if (podeEditar) {
                        <button
                          mat-button
                          type="button"
                          [matMenuTriggerFor]="menuTarefa"
                          [attr.aria-label]="'Mais ações: ' + t.titulo"
                        >
                          Mais
                        </button>
                        <mat-menu #menuTarefa="matMenu">
                          <button mat-menu-item type="button" (click)="editarTarefa(t)">
                            Editar
                          </button>
                          <button mat-menu-item type="button" (click)="excluirTarefa(t)">
                            Excluir
                          </button>
                        </mat-menu>
                      }
                    </li>
                  }
                </ul>
                @if (concluidas().length) {
                  <details>
                    <summary>Concluídas ({{ concluidas().length }})</summary>
                    <ul class="tarefas feitas">
                      @for (t of concluidas(); track t.id) {
                        <li>
                          <div class="texto">
                            <span class="titulo">{{ t.titulo }}</span>
                            <span class="meta"
                              >{{ tiposTarefa[t.tipo] }} · concluída em
                              {{ t.concluidaEm | date: 'dd/MM HH:mm' }}</span
                            >
                          </div>
                          @if (podeEditar) {
                            <button mat-button type="button" (click)="reabrir(t)">Reabrir</button>
                          }
                        </li>
                      }
                    </ul>
                  </details>
                }
              </section>

              <section class="cartao" aria-labelledby="t-historico">
                <h2 id="t-historico">Histórico</h2>
                @if (podeEditar) {
                  <form class="registrar" (ngSubmit)="registrar()" novalidate>
                    <mat-form-field class="tipo">
                      <mat-label>Tipo</mat-label>
                      <mat-select [formControl]="tipoInteracao">
                        @for (t of manuais; track t) {
                          <mat-option [value]="t">{{ tiposInteracao[t] }}</mat-option>
                        }
                      </mat-select>
                    </mat-form-field>
                    <mat-form-field class="texto-interacao">
                      <mat-label>O que aconteceu</mat-label>
                      <textarea
                        matInput
                        [formControl]="descricao"
                        rows="2"
                        maxlength="4000"
                      ></textarea>
                      <mat-hint>Ex.: Respondeu no LinkedIn, pediu para ligar na segunda</mat-hint>
                    </mat-form-field>
                    <button mat-stroked-button type="submit" [disabled]="registrando()">
                      Registrar
                    </button>
                  </form>
                }
                <ol class="linha-do-tempo">
                  @for (i of interacoes(); track i.id) {
                    <li [class.sistema]="!manual(i.tipo)">
                      <span class="quando"
                        >{{ i.em | date: 'dd/MM/yyyy HH:mm' }} · {{ tiposInteracao[i.tipo] }} ·
                        {{ i.autor?.nome ?? 'Sistema' }}</span
                      >
                      <p>{{ i.descricao }}</p>
                    </li>
                  } @empty {
                    <li class="vazio">Nada registrado ainda.</li>
                  }
                </ol>
              </section>
            </div>
          </div>
        }
      }
    }
  `,
  styles: `
    .origem {
      display: flex;
      flex-wrap: wrap;
      gap: 4px;
    }
    .cabecalho {
      display: flex;
      flex-wrap: wrap;
      gap: 12px;
      justify-content: space-between;
      align-items: flex-start;
      margin-bottom: 16px;
    }
    h1 {
      margin: 0 0 4px;
    }
    .sub {
      margin: 0;
      color: var(--ink-2);
      display: flex;
      gap: 6px;
      align-items: center;
      flex-wrap: wrap;
    }
    .acoes {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
    }
    .aviso-perda {
      padding: 12px 16px;
      border-radius: 10px;
      background: var(--bg-alt);
      border: 1px solid var(--line);
      margin: 0 0 16px;
    }
    .grade {
      display: grid;
      grid-template-columns: minmax(260px, 1fr) 2fr;
      gap: 16px;
      align-items: start;
    }
    .coluna {
      display: flex;
      flex-direction: column;
      gap: 16px;
      min-width: 0;
    }
    .cartao {
      padding: 16px 20px;
    }
    h2 {
      margin: 0 0 12px;
    }
    h3 {
      font-size: 0.875rem;
      margin: 16px 0 4px;
    }
    dl {
      margin: 0;
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    dt {
      font-size: 0.75rem;
      color: var(--ink-2);
    }
    dd {
      margin: 0;
      overflow-wrap: anywhere;
      display: flex;
      gap: 6px;
      align-items: center;
      flex-wrap: wrap;
    }
    dd a {
      color: var(--brand-dark);
    }
    .obs {
      white-space: pre-line;
      margin: 0;
    }
    .topo {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 8px;
      margin-bottom: 8px;
    }
    .topo h2 {
      margin: 0;
    }
    .vazio {
      color: var(--ink-2);
      margin: 0;
    }
    .tarefas {
      list-style: none;
      margin: 0;
      padding: 0;
    }
    .tarefas li {
      display: flex;
      align-items: center;
      gap: 8px;
      padding: 6px 0;
      border-top: 1px solid var(--line);
    }
    .tarefas li:first-child {
      border-top: 0;
    }
    .concluir {
      color: var(--ok);
      flex: none;
    }
    .concluir svg {
      width: 24px;
      height: 24px;
    }
    .texto {
      display: flex;
      flex-direction: column;
      flex: 1;
      min-width: 0;
    }
    .titulo {
      font-weight: 600;
    }
    .feitas .titulo {
      font-weight: 400;
      text-decoration: line-through;
      color: var(--ink-2);
    }
    .meta {
      font-size: 0.8125rem;
      color: var(--ink-2);
      display: flex;
      flex-wrap: wrap;
      gap: 4px;
      align-items: center;
    }
    .badge.alerta {
      background: var(--perigo-bg);
      color: var(--perigo);
      border-color: transparent;
    }
    details {
      margin-top: 12px;
    }
    summary {
      cursor: pointer;
      color: var(--ink-2);
    }
    .registrar {
      display: flex;
      flex-wrap: wrap;
      gap: 8px 12px;
      align-items: flex-start;
      margin-bottom: 12px;
    }
    .registrar .tipo {
      flex: 0 1 200px;
    }
    .registrar .texto-interacao {
      flex: 1 1 280px;
    }
    .registrar button {
      margin-top: 8px;
    }
    .linha-do-tempo {
      list-style: none;
      margin: 0;
      padding: 0 0 0 16px;
      border-left: 2px solid var(--line);
    }
    .linha-do-tempo li {
      position: relative;
      padding: 0 0 14px 4px;
    }
    .linha-do-tempo li::before {
      content: '';
      position: absolute;
      left: -23px;
      top: 5px;
      width: 10px;
      height: 10px;
      border-radius: 50%;
      background: var(--brand);
      border: 2px solid #fff;
    }
    .linha-do-tempo li.sistema::before {
      background: var(--ink-2);
    }
    .quando {
      font-size: 0.75rem;
      color: var(--ink-2);
    }
    .linha-do-tempo p {
      margin: 2px 0 0;
      white-space: pre-line;
    }
    @media (max-width: 899.98px) {
      .grade {
        grid-template-columns: 1fr;
      }
    }
  `,
})
export class FichaLead {
  private readonly api = inject(VendasApi);
  private readonly acoes = inject(AcoesDeVendas);
  private readonly aviso = inject(MatSnackBar);
  private readonly router = inject(Router);
  private readonly sessao = inject(Sessao);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id')!;

  protected readonly podeEditar = this.sessao.pode('vendas:editar');
  protected readonly podeCadastrarEmpresa = this.sessao.pode('clientes:criar');
  protected readonly canais = CANAIS;
  protected readonly estagios = ESTAGIOS_DO_LEAD;
  protected readonly funil = FUNIL;
  protected readonly tiposTarefa = TIPOS_DE_TAREFA;
  protected readonly tiposInteracao = TIPOS_DE_INTERACAO;
  protected readonly manuais = INTERACOES_MANUAIS;
  protected readonly iconeConcluir = ICONE_CONCLUIR;
  protected readonly moeda = formatarMoeda;
  protected readonly telefone = formatarTelefone;
  protected readonly documento = formatarDocumento;

  protected readonly lead = signal<Lead | null>(null);
  protected readonly tarefas = signal<Tarefa[]>([]);
  protected readonly interacoes = signal<Interacao[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly registrando = signal(false);
  protected readonly abertas = computed(() => this.tarefas().filter((t) => !t.concluidaEm));
  protected readonly concluidas = computed(() => this.tarefas().filter((t) => t.concluidaEm));
  protected readonly dias = computed(() =>
    this.lead() ? diasDesde(this.lead()!.estagioDesde) : 0,
  );

  protected readonly tipoInteracao = new FormControl<TipoDeInteracao>('NOTA', {
    nonNullable: true,
  });
  protected readonly descricao = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required],
  });

  constructor() {
    forkJoin([
      this.api.lead(this.id),
      this.api.tarefasDoLead(this.id),
      this.api.interacoes(this.id),
    ]).subscribe({
      next: ([l, t, i]) => {
        this.lead.set(l);
        this.tarefas.set(t);
        this.interacoes.set(i);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }

  protected situacao(t: Tarefa) {
    return prazo(t.venceEm);
  }

  protected manual(tipo: TipoDeInteracao): boolean {
    return INTERACOES_MANUAIS.includes(tipo);
  }

  /** wa.me pede o número com DDI; o cadastro guarda só DDD + número. */
  protected whatsappComDdi(numero: string): string {
    return numero.length <= 11 ? `55${numero}` : numero;
  }

  private recarregarHistorico(): void {
    this.api.interacoes(this.id).subscribe((i) => this.interacoes.set(i));
  }

  private recarregarTarefas(): void {
    this.api.tarefasDoLead(this.id).subscribe((t) => this.tarefas.set(t));
  }

  protected editar(): void {
    this.acoes.editarLead(this.lead()).subscribe((l) => {
      this.lead.set(l);
      this.recarregarHistorico();
    });
  }

  protected mover(estagio: EstagioDoLead): void {
    this.acoes.mover(this.lead()!, estagio).subscribe({
      next: (l) => {
        this.lead.set(l);
        this.recarregarHistorico();
        if (estagio === 'GANHO' && this.podeCadastrarEmpresa) {
          this.aviso
            .open(
              `${l.nome} ganho! Cadastre a empresa para começar o onboarding.`,
              'Cadastrar empresa',
              { duration: 10000 },
            )
            .onAction()
            .subscribe(() =>
              this.router.navigate(['/empresas/nova'], { queryParams: { lead: l.id } }),
            );
        }
      },
      error: (e) => this.aviso.open(mensagemDeErro(e, 'Não foi possível mudar o estágio.'), 'Ok'),
    });
  }

  protected novaTarefa(): void {
    this.acoes.editarTarefa(this.lead()!, null).subscribe(() => this.recarregarTarefas());
  }

  protected editarTarefa(t: Tarefa): void {
    this.acoes.editarTarefa(this.lead()!, t).subscribe(() => this.recarregarTarefas());
  }

  protected concluir(t: Tarefa): void {
    this.acoes.concluir(t).subscribe(() => {
      this.recarregarTarefas();
      this.recarregarHistorico();
    });
  }

  protected reabrir(t: Tarefa): void {
    this.api.reabrir(t.id).subscribe({
      next: () => this.recarregarTarefas(),
      error: (e) => this.aviso.open(mensagemDeErro(e, 'Não foi possível reabrir a tarefa.'), 'Ok'),
    });
  }

  protected excluirTarefa(t: Tarefa): void {
    this.api.excluirTarefa(t.id).subscribe({
      next: () => {
        this.recarregarTarefas();
        this.aviso.open('Tarefa excluída.', 'Ok', { duration: 3000 });
      },
      error: (e) => this.aviso.open(mensagemDeErro(e, 'Não foi possível excluir a tarefa.'), 'Ok'),
    });
  }

  protected registrar(): void {
    const texto = this.descricao.value.trim();
    if (!texto) {
      this.descricao.markAsTouched();
      return;
    }
    this.registrando.set(true);
    this.api.registrar(this.id, this.tipoInteracao.value, texto).subscribe({
      next: (i) => {
        this.registrando.set(false);
        this.interacoes.update((l) => [i, ...l]);
        this.descricao.reset('');
      },
      error: (e) => {
        this.registrando.set(false);
        this.aviso.open(mensagemDeErro(e, 'Não foi possível registrar.'), 'Ok');
      },
    });
  }
}
