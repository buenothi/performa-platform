import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormArray, FormBuilder, FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';
import {
  CatalogoApi,
  Contato,
  Contrato,
  ContratosApi,
  DadosContrato,
  Empresa,
  EmpresasApi,
  INDICES,
  IndiceReajuste,
  ModeloResumo,
  ModelosApi,
  PedirMotivo,
  ServicoDoCatalogo,
  STATUS_CONTRATO,
  StatusContrato,
  Sessao,
  classeDoStatus,
  formatarMoeda,
  mensagemDeErro,
  opcoes,
  pendenciasDoErro,
  Icone,
  Trilha,
} from '@performa/shared';
import { forkJoin } from 'rxjs';

type ItemForm = FormGroup<{
  descricao: FormControl<string>;
  quantidade: FormControl<number>;
  valorUnitario: FormControl<number | null>;
  valorImplantacao: FormControl<number | null>;
}>;

/** Ciclo normal do contrato, na ordem; Cancelado fica fora e encerra o ciclo em qualquer ponto. */
const CICLO_DO_CONTRATO: StatusContrato[] = ['RASCUNHO', 'AGUARDANDO_ASSINATURA', 'ASSINADO', 'ATIVO'];
type SituacaoDaEtapa = 'feita' | 'atual' | 'pendente' | 'cancelada';

const ATORES: Record<string, string> = { OPERADOR: 'time Performa', CLIENTE: 'cliente', SISTEMA: 'sistema' };

/**
 * Contrato de uma empresa: monta o rascunho (modelo, itens, condições), mostra o documento como vai sair e o que
 * falta, e conduz as ações de cada status. O texto vem do modelo; aqui só entram os dados.
 */
@Component({
  selector: 'app-contrato',
  imports: [
    Icone, Trilha,
    DatePipe, ReactiveFormsModule, RouterLink, MatButtonModule, MatCheckboxModule, MatFormFieldModule,
    MatInputModule, MatMenuModule, MatSelectModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (empresa(); as e) {
      <pf-trilha [itens]="[{ rotulo: 'Contratos', rota: '/contratos' }, { rotulo: contrato()?.numero ?? (contratoId() ? 'Contrato' : 'Novo contrato') }]" />
    }
    @if (erro()) {
      <p class="alerta" role="alert">{{ erro() }}</p>
    } @else if (!pronto()) {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando contrato"></div>
    } @else {
      <!-- Cabeçalho: título e metadados à esquerda; uma barra de ações à direita, com a ação do status por último
           e as ações perigosas (cancelar) no menu "Mais ações", longe do clique fácil. -->
      <div class="cabecalho">
        <div class="titulo">
          <h1><pf-icone nome="contratos" />{{ contrato()?.numero ?? 'Novo contrato' }}</h1>
          <p class="meta">
            @if (contrato(); as c) { <span [class]="'badge ' + classe(c.status)">{{ rotulo[c.status] }}</span> }
            @if (empresa(); as e) { <a [routerLink]="['/empresas', e.id]" [queryParams]="{ aba: 'contratos' }">{{ e.razaoSocial }}</a> }
            @if (contrato()?.modelo; as m) { <span class="mudo">Modelo “{{ m.nome }}”, versão {{ m.versao }}</span> }
          </p>
        </div>
        @if (contrato(); as c) {
          <div class="acoes-topo">
            @if (c.documento) { <a mat-stroked-button [href]="pdf()" target="_blank" rel="noopener">Abrir PDF</a> }
            @if (podeEditar()) {
              @switch (c.status) {
                @case ('RASCUNHO') {
                  <button mat-flat-button type="button" (click)="enviar()" [disabled]="ocupado() || alterado() || pendencias().length > 0">
                    Enviar para aceite do cliente
                  </button>
                }
                @case ('AGUARDANDO_ASSINATURA') {
                  <button mat-stroked-button type="button" (click)="reabrir()" [disabled]="ocupado()">Reabrir para corrigir</button>
                }
              }
            }
            @if (c.status === 'ASSINADO' && sessao.pode('contratos:ativar')) {
              <button mat-flat-button type="button" (click)="ativar()" [disabled]="ocupado()">Ativar agora</button>
            }
            @if (podeCancelar()) {
              <button mat-icon-button type="button" [matMenuTriggerFor]="maisAcoes" aria-label="Mais ações" [disabled]="ocupado()">
                <svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true"><path fill="currentColor" d="M12 20q-.83 0-1.41-.59Q10 18.83 10 18t.59-1.41Q11.17 16 12 16t1.41.59Q14 17.17 14 18t-.59 1.41Q12.83 20 12 20Zm0-6q-.83 0-1.41-.59Q10 12.83 10 12t.59-1.41Q11.17 10 12 10t1.41.59Q14 11.17 14 12t-.59 1.41Q12.83 14 12 14Zm0-6q-.83 0-1.41-.59Q10 6.83 10 6t.59-1.41Q11.17 4 12 4t1.41.59Q14 5.17 14 6t-.59 1.41Q12.83 8 12 8Z"/></svg>
              </button>
              <mat-menu #maisAcoes="matMenu" xPosition="before">
                <button mat-menu-item type="button" class="perigo" (click)="cancelar()">Cancelar contrato</button>
              </mat-menu>
            }
          </div>
        }
      </div>

      @if (contrato(); as c) {
        @if (c.status === 'RASCUNHO' && (alterado() || pendencias().length)) {
          <p class="mudo dica">
            @if (alterado()) { Salve o rascunho para atualizar o documento e as pendências. }
            @else { Resolva as pendências para enviar. }
          </p>
        }
        @if (c.status === 'AGUARDANDO_ASSINATURA') {
          <p class="cartao aviso">Enviado em {{ c.documento?.geradoEm | date: 'dd/MM/yyyy HH:mm' }}. O cliente lê e aceita pelo Smart Cloud. Para mudar algo, reabra o contrato: o documento enviado deixa de valer.</p>
        }
        @if (c.documento?.aceite; as a) {
          <p class="cartao aviso ok">Aceito pelo cliente em {{ a.em | date: 'dd/MM/yyyy HH:mm' }}@if (a.ip) { (IP {{ a.ip }})}.
            @if (c.status === 'ASSINADO') { Entra em vigor em {{ c.vigenciaInicio | date: 'dd/MM/yyyy' }}. }
          </p>
        }
      }

      <div class="grade">
        @if (contrato(); as c) {
          @if (!editavel()) {
            <!-- Fora de rascunho o contrato não muda aqui: mostra os dados como leitura, não como formulário travado. -->
            <section class="cartao leitura" aria-label="Dados do contrato">
              <h2>Modelo e signatário</h2>
              <dl>
                <dt>Modelo</dt><dd>{{ c.modelo ? c.modelo.nome + ', versão ' + c.modelo.versao : '—' }}</dd>
                <dt>Quem assina</dt><dd>{{ nomeDoSignatario() }}</dd>
              </dl>

              <h2>Itens</h2>
              <div class="tabela-itens">
                <table>
                  <caption class="sr">Itens do contrato</caption>
                  <thead><tr><th scope="col">Descrição</th><th scope="col" class="numero">Qtd.</th><th scope="col" class="numero">Mensal por unidade</th><th scope="col" class="numero">Implantação</th></tr></thead>
                  <tbody>
                    @for (i of c.itens; track $index) {
                      <tr><td>{{ i.descricao }}</td><td class="numero">{{ i.quantidade }}</td><td class="numero">{{ moeda(i.valorUnitario) }}</td><td class="numero">{{ i.valorImplantacao ? moeda(i.valorImplantacao) : '—' }}</td></tr>
                    }
                  </tbody>
                </table>
              </div>
              <p class="totais">Mensal <strong>{{ moeda(totais().mensal) }}</strong> · Implantação <strong>{{ moeda(totais().implantacao) }}</strong></p>

              <h2>Condições</h2>
              <dl>
                <dt>Início da vigência</dt><dd>{{ c.vigenciaInicio ? (c.vigenciaInicio | date: 'dd/MM/yyyy') : '—' }}</dd>
                <dt>Vigência</dt><dd>{{ c.vigenciaMeses }} meses{{ c.renovacaoAutomatica ? ', renova automaticamente' : ', sem renovação automática' }}</dd>
                <dt>Reajuste</dt><dd>{{ rotuloIndice[c.indiceReajuste] ?? c.indiceReajuste }}</dd>
                <dt>Aviso prévio</dt><dd>{{ c.avisoPrevioDias }} dias</dd>
                <dt>Fidelidade</dt><dd>{{ c.fidelidadeMeses ? c.fidelidadeMeses + ' meses' : 'Sem fidelidade' }}</dd>
              </dl>

              @if (camposManuais().length) {
                <h2>Campos do modelo</h2>
                <dl>
                  @for (nome of camposManuais(); track nome) {
                    <dt>{{ nome.replaceAll('_', ' ') }}</dt><dd>{{ c.variaveisManuais[nome] || '—' }}</dd>
                  }
                </dl>
              }
            </section>
          }
        }
        @if (editavel() || !contrato()) {
        <form class="cartao formulario" [formGroup]="form" (ngSubmit)="salvar()">
          <fieldset [disabled]="!editavel()">
            <legend class="sr">Dados do contrato</legend>
            <h2>Modelo e signatário</h2>
            <div class="linha">
              <mat-form-field class="largo">
                <mat-label>Modelo</mat-label>
                <mat-select formControlName="modeloId" required (selectionChange)="trocouModelo($event.value)">
                  @for (m of modelosPublicados(); track m.id) { <mat-option [value]="m.id">{{ m.nome }} (v{{ m.versaoPublicada }})</mat-option> }
                </mat-select>
                @if (modelosPublicados().length === 0) { <mat-hint>Publique um modelo antes, em Modelos.</mat-hint> }
              </mat-form-field>
              <mat-form-field class="largo">
                <mat-label>Quem assina pela empresa</mat-label>
                <mat-select formControlName="signatarioId">
                  @for (s of signatarios(); track s.id) { <mat-option [value]="s.id">{{ s.nome }}{{ s.cargo ? ' · ' + s.cargo : '' }}</mat-option> }
                </mat-select>
                @if (signatarios().length === 0) { <mat-hint>Nenhum contato com papel Signatário.</mat-hint> }
                @else if (!form.controls.signatarioId.value) { <mat-hint>Vazio: assina o primeiro signatário cadastrado.</mat-hint> }
              </mat-form-field>
            </div>

            <h2>Itens</h2>
            <div formArrayName="itens" class="itens">
              @for (item of itens.controls; track item; let i = $index) {
                <div class="item" [formGroupName]="i">
                  <mat-form-field class="desc">
                    <mat-label>Descrição</mat-label>
                    <input matInput formControlName="descricao" maxlength="300" required />
                  </mat-form-field>
                  <mat-form-field class="qtd">
                    <mat-label>Qtd.</mat-label>
                    <input matInput type="number" min="1" formControlName="quantidade" required />
                  </mat-form-field>
                  <mat-form-field class="valor">
                    <mat-label>Mensal por unidade (R$)</mat-label>
                    <input matInput type="number" min="0" step="0.01" formControlName="valorUnitario" required />
                  </mat-form-field>
                  <mat-form-field class="valor">
                    <mat-label>Implantação (R$)</mat-label>
                    <input matInput type="number" min="0" step="0.01" formControlName="valorImplantacao" />
                  </mat-form-field>
                  @if (editavel()) {
                    <button mat-button type="button" class="remover" (click)="removerItem(i)" [attr.aria-label]="'Remover item ' + (i + 1)">Remover</button>
                  }
                </div>
              }
              @if (editavel()) {
                <div class="adicionar">
                  @if (catalogo().length) {
                    <button mat-flat-button type="button" [matMenuTriggerFor]="menuCatalogo">Adicionar do catálogo</button>
                    <mat-menu #menuCatalogo="matMenu">
                      @for (s of catalogo(); track s.id) {
                        <button mat-menu-item type="button" (click)="adicionarDoCatalogo(s)">
                          <span>{{ s.nome }}</span>
                          <span class="preco-menu">{{ moeda(s.valorMensal) }}{{ s.cobranca === 'POR_USUARIO' ? ' por usuário' : '' }}/mês</span>
                        </button>
                      }
                    </mat-menu>
                  }
                  <button mat-stroked-button type="button" (click)="adicionarItem()">{{ catalogo().length ? 'Item avulso' : 'Adicionar item' }}</button>
                </div>
              }
              <p class="totais">Mensal <strong>{{ moeda(totais().mensal) }}</strong> · Implantação <strong>{{ moeda(totais().implantacao) }}</strong></p>
            </div>

            <h2>Condições</h2>
            <div class="linha">
              <mat-form-field>
                <mat-label>Início da vigência</mat-label>
                <input matInput type="date" formControlName="vigenciaInicio" required />
              </mat-form-field>
              <mat-form-field class="curto">
                <mat-label>Vigência (meses)</mat-label>
                <input matInput type="number" min="1" max="120" formControlName="vigenciaMeses" required />
              </mat-form-field>
              <mat-form-field class="curto">
                <mat-label>Reajuste</mat-label>
                <mat-select formControlName="indiceReajuste">
                  @for (i of indices; track i[0]) { <mat-option [value]="i[0]">{{ i[1] }}</mat-option> }
                </mat-select>
              </mat-form-field>
              <mat-form-field class="curto">
                <mat-label>Aviso prévio (dias)</mat-label>
                <input matInput type="number" min="0" max="365" formControlName="avisoPrevioDias" required />
              </mat-form-field>
              <mat-form-field class="curto">
                <mat-label>Fidelidade (meses)</mat-label>
                <input matInput type="number" min="1" max="120" formControlName="fidelidadeMeses" />
                <mat-hint>Vazio: sem fidelidade</mat-hint>
              </mat-form-field>
            </div>
            <mat-checkbox formControlName="renovacaoAutomatica">Renova automaticamente no fim da vigência</mat-checkbox>

            @if (camposManuais().length) {
              <h2>Campos do modelo</h2>
              <div formGroupName="variaveisManuais" class="manuais">
                @for (nome of camposManuais(); track nome) {
                  <mat-form-field>
                    <mat-label>{{ nome.replaceAll('_', ' ') }}</mat-label>
                    <textarea matInput [formControlName]="nome" rows="2" maxlength="5000"></textarea>
                  </mat-form-field>
                }
              </div>
            }
          </fieldset>

          @if (editavel()) {
            <div class="acoes">
              <button mat-flat-button type="submit" [disabled]="ocupado() || (!alterado() && !!contrato())">
                {{ contrato() ? 'Salvar rascunho' : 'Criar rascunho' }}
              </button>
            </div>
          }
        </form>
        }

        <aside class="lateral">
          <section class="cartao" aria-labelledby="t-pend">
            <h2 id="t-pend">{{ contrato()?.status === 'RASCUNHO' || !contrato() ? 'Antes de enviar' : 'Documento' }}</h2>
            @if (!contrato()) {
              <p class="mudo">Crie o rascunho para ver o documento preenchido e o que falta.</p>
            } @else if (contrato()!.status === 'RASCUNHO') {
              @if (pendencias().length) {
                <ul class="pendencias">@for (p of pendencias(); track p) { <li>{{ p }}</li> }</ul>
                @if (empresa(); as e) {
                  <p class="mudo">Cadastro e contatos ficam na <a [routerLink]="['/empresas', e.id]">ficha da empresa</a>.</p>
                }
              } @else {
                <p class="ok-texto">Tudo pronto para enviar.</p>
              }
            } @else if (contrato()!.documento; as d) {
              <p class="mudo">Gerado em {{ d.geradoEm | date: 'dd/MM/yyyy HH:mm' }}. Código de verificação (SHA-256):</p>
              <p class="hash">{{ d.hashSha256 }}</p>
            }
          </section>
          @if (previa(); as html) {
            <section class="cartao previa" aria-label="Documento">
              <iframe title="Documento do contrato" sandbox="" [srcdoc]="html"></iframe>
            </section>
          }
          <section class="cartao" aria-labelledby="t-hist">
            <h2 id="t-hist">Linha do tempo</h2>
            <div class="tempo-grade">
              <!-- Etapas do contrato: o que já passou, a etapa atual e o que falta. -->
              <ol class="etapas" aria-label="Etapas do contrato">
                @for (e of etapas(); track e.status) {
                  <li [class]="e.situacao" [attr.aria-current]="e.situacao === 'atual' || e.situacao === 'cancelada' ? 'step' : null">
                    <span class="marca" aria-hidden="true">
                      @if (e.situacao === 'feita') {
                        <svg viewBox="0 0 24 24"><path fill="currentColor" d="M9.55 18 3.85 12.3l1.43-1.43 4.27 4.28 9.17-9.18 1.43 1.43Z"/></svg>
                      } @else if (e.situacao === 'cancelada') {
                        <svg viewBox="0 0 24 24"><path fill="currentColor" d="M6.4 19 5 17.6l5.6-5.6L5 6.4 6.4 5l5.6 5.6L17.6 5 19 6.4 13.4 12l5.6 5.6-1.4 1.4-5.6-5.6Z"/></svg>
                      }
                    </span>
                    <span class="nome">{{ rotulo[e.status] }}</span>
                    <span class="sr">{{ situacoes[e.situacao] }}</span>
                  </li>
                }
              </ol>
              @if (contrato()?.historico?.length) {
                <ol class="tempo" aria-label="Mudanças de status">
                  @for (h of historicoRecente(); track $index) {
                    <li><time [attr.datetime]="h.em">{{ h.em | date: 'dd/MM/yyyy HH:mm' }}</time>
                      {{ rotulo[h.para] }} <span class="mudo">pelo {{ atores[h.atorTipo] }}</span>
                      @if (h.motivo) { <br /><span class="mudo">“{{ h.motivo }}”</span> }
                    </li>
                  }
                </ol>
              } @else {
                <p class="mudo">{{ contrato() ? 'Nenhuma mudança de status ainda.' : 'O contrato começa como rascunho ao salvar.' }}</p>
              }
            </div>
          </section>
        </aside>
      </div>
    }
  `,
  styles: `
    .cabecalho { display: flex; flex-wrap: wrap; gap: 12px 16px; align-items: flex-start; justify-content: space-between; margin-bottom: 16px; }
    .cabecalho h1 { margin: 0; }
    .titulo { flex: 1 1 400px; }
    .meta { display: flex; flex-wrap: wrap; align-items: center; gap: 4px 12px; margin: 8px 0 0; }
    .meta a { color: var(--ink); font-weight: 600; }
    .acoes-topo { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 8px; align-items: center; }
    .acoes-topo .mat-mdc-button-base { white-space: nowrap; }
    .perigo { color: var(--perigo); }
    .leitura dl { display: grid; grid-template-columns: minmax(140px, max-content) 1fr; gap: 8px 16px; margin: 0; }
    .leitura dt { color: var(--ink-2); }
    dd { margin: 0; }
    .tabela-itens { overflow-x: auto; }
    .tabela-itens table { width: 100%; border-spacing: 0; }
    .tabela-itens :is(th, td) { text-align: left; padding: 8px; border-bottom: 1px solid var(--line); }
    .tabela-itens th { color: var(--ink-2); font-size: .8125rem; }
    .tabela-itens .numero { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
    @media (max-width: 640px) {
      .acoes-topo { width: 100%; flex-wrap: nowrap; }
      .acoes-topo > a, .acoes-topo > button:not([mat-icon-button]) { flex: 1 1 auto; }
      .leitura dl { grid-template-columns: 1fr; gap: 0; }
      .leitura dd { margin-bottom: 8px; }
    }
    .mudo { color: var(--ink-2); }
    .dica { margin: 0 0 12px; }
    .aviso { padding: 12px 16px; margin: 0 0 12px; }
    .aviso.ok { border-color: var(--ok); }
    .grade { display: grid; grid-template-columns: minmax(0, 3fr) minmax(320px, 2fr); gap: 16px; align-items: start; }
    @media (max-width: 1100px) { .grade { grid-template-columns: minmax(0, 1fr); } }
    fieldset { border: 0; margin: 0; padding: 0; min-width: 0; }
    h2 { font-size: 1.05rem; margin: 20px 0 8px; }
    :is(fieldset, .leitura) > h2:first-of-type { margin-top: 0; }
    .linha { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-start; }
    .linha mat-form-field { flex: 1 1 160px; }
    .linha .largo { flex: 1 1 260px; }
    .linha .curto { flex: 0 1 150px; }
    .itens { display: flex; flex-direction: column; gap: 4px; }
    .item { display: flex; flex-wrap: wrap; gap: 12px 8px; align-items: flex-start; padding-bottom: 8px; border-bottom: 1px dashed var(--line); }
    .item .desc { flex: 3 1 240px; }
    .adicionar { display: flex; flex-wrap: wrap; gap: 8px; }
    .preco-menu { display: block; color: var(--ink-2); font-size: .75rem; }
    .item .qtd { flex: 0 1 90px; }
    .item .valor { flex: 1 1 150px; }
    .remover { margin-top: 10px; }
    .totais { margin: 8px 0 0; text-align: right; }
    .manuais { display: grid; gap: 4px; }
    .acoes { margin-top: 16px; display: flex; gap: 8px; }
    .lateral { display: grid; gap: 16px; position: sticky; top: 16px; }
    .lateral .cartao { padding: 16px; }
    .lateral h2 { margin-top: 0; }
    .pendencias { margin: 0; padding-left: 20px; color: var(--atencao); }
    .pendencias li { margin-bottom: 4px; }
    .ok-texto { color: var(--ok); font-weight: 600; margin: 0; }
    .hash { font: 12px/1.4 ui-monospace, Menlo, Consolas, monospace; word-break: break-all; margin: 4px 0 0; }
    .previa { padding: 0 !important; overflow: hidden; }
    .previa iframe { display: block; width: 100%; height: 70vh; border: 0; background: #fff; }
    .tempo-grade { display: grid; grid-template-columns: minmax(120px, auto) 1fr; gap: 20px; align-items: start; }
    .tempo-grade > p { margin: 0; }
    @media (max-width: 420px) { .tempo-grade { grid-template-columns: 1fr; } }
    /* Linha vertical de etapas: feita (marca cheia), atual (anel na cor da marca), pendente (cinza). */
    .etapas { list-style: none; margin: 0; padding: 0; }
    .etapas li { position: relative; display: flex; align-items: center; gap: 10px; min-height: 40px; font-size: .875rem; color: var(--ink-2); }
    .etapas li:not(:last-child)::after {
      content: ''; position: absolute; left: 9px; top: 30px; bottom: -10px; width: 2px; background: var(--line);
    }
    .etapas li.feita:not(:last-child)::after { background: var(--brand-dark); }
    .marca {
      flex: none; position: relative; z-index: 1; width: 20px; height: 20px; border-radius: 50%;
      border: 2px solid var(--line); background: #fff; display: grid; place-items: center;
    }
    .marca svg { width: 14px; height: 14px; }
    .feita .marca { background: var(--brand-dark); border-color: var(--brand-dark); color: #fff; }
    .feita { color: var(--ink); }
    .atual .marca { border-color: var(--brand-dark); box-shadow: inset 0 0 0 4px #fff, inset 0 0 0 10px var(--brand-dark); }
    .atual .nome, .cancelada .nome { font-weight: 600; color: var(--ink); }
    .cancelada .marca { background: var(--perigo); border-color: var(--perigo); color: #fff; }
    .cancelada .nome { color: var(--perigo); }
    .tempo { list-style: none; margin: 0; padding: 0; display: grid; gap: 8px; font-size: .925rem; }
    .tempo time { display: block; font-size: .8125rem; color: var(--ink-2); }
  `,
})
export class ContratoPage implements OnInit {
  readonly empresaId = input.required<string>();
  /** Vazio em /contratos/novo?empresaId=... */
  readonly contratoId = input<string>();

  protected readonly sessao = inject(Sessao);
  private readonly api = inject(ContratosApi);
  private readonly modelosApi = inject(ModelosApi);
  private readonly empresasApi = inject(EmpresasApi);
  private readonly motivo = inject(PedirMotivo);
  private readonly aviso = inject(MatSnackBar);
  private readonly router = inject(Router);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly fb = inject(FormBuilder).nonNullable;

  protected readonly empresa = signal<Empresa | null>(null);
  /** Serviços ativos do catálogo, para preencher itens. */
  protected readonly catalogo = signal<ServicoDoCatalogo[]>([]);
  private readonly catalogoApi = inject(CatalogoApi);
  protected readonly contrato = signal<Contrato | null>(null);
  protected readonly modelos = signal<ModeloResumo[]>([]);
  protected readonly contatos = signal<Contato[]>([]);
  protected readonly camposManuais = signal<string[]>([]);
  protected readonly pendencias = signal<string[]>([]);
  protected readonly previa = signal<SafeHtml | null>(null);
  protected readonly erro = signal<string | null>(null);
  protected readonly pronto = signal(false);
  protected readonly ocupado = signal(false);

  protected readonly rotulo = STATUS_CONTRATO;
  protected readonly atores = ATORES;
  protected readonly classe = classeDoStatus;
  protected readonly moeda = formatarMoeda;
  protected readonly indices = opcoes(INDICES);

  protected readonly form = this.fb.group({
    modeloId: this.fb.control('', Validators.required),
    signatarioId: new FormControl<string | null>(null),
    vigenciaInicio: this.fb.control(''),
    vigenciaMeses: this.fb.control(12, [Validators.required, Validators.min(1), Validators.max(120)]),
    renovacaoAutomatica: this.fb.control(true),
    indiceReajuste: this.fb.control<IndiceReajuste>('IPCA'),
    avisoPrevioDias: this.fb.control(30, [Validators.required, Validators.min(0), Validators.max(365)]),
    fidelidadeMeses: new FormControl<number | null>(null),
    itens: this.fb.array<ItemForm>([]),
    variaveisManuais: this.fb.group<Record<string, FormControl<string>>>({}),
  });
  protected get itens(): FormArray<ItemForm> {
    return this.form.controls.itens;
  }
  private readonly valor = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });
  private readonly salvo = signal('');
  protected readonly alterado = computed(() => {
    this.valor();
    return JSON.stringify(this.dados()) !== this.salvo();
  });

  protected readonly podeEditar = computed(() => this.sessao.pode('contratos:editar'));
  protected readonly editavel = computed(() => this.podeEditar() && (!this.contrato() || this.contrato()!.status === 'RASCUNHO'));
  /** Cancelar fica no menu "Mais ações" enquanto o contrato ainda não foi aceito. */
  protected readonly podeCancelar = computed(() => {
    const st = this.contrato()?.status;
    return this.podeEditar() && (st === 'RASCUNHO' || st === 'AGUARDANDO_ASSINATURA');
  });
  protected readonly nomeDoSignatario = computed(() => {
    const id = this.contrato()?.signatarioId;
    const s = id ? this.contatos().find((c) => c.id === id) : this.signatarios()[0];
    if (!s) return 'Nenhum signatário cadastrado';
    return s.nome + (s.cargo ? ` · ${s.cargo}` : '') + (id ? '' : ' (primeiro signatário cadastrado)');
  });
  protected readonly rotuloIndice: Record<string, string> = INDICES;
  protected readonly modelosPublicados = computed(() => this.modelos().filter((m) => m.versaoPublicada));
  protected readonly signatarios = computed(() => this.contatos().filter((c) => c.papeis.includes('SIGNATARIO')));
  protected readonly situacoes: Record<SituacaoDaEtapa, string> = {
    feita: '(concluída)', atual: '(etapa atual)', pendente: '(falta)', cancelada: '(contrato cancelado)',
  };
  /**
   * Etapas do ciclo normal com a situação de cada uma. Cancelado entra no fim, no lugar do que faltava,
   * e as etapas que o contrato chegou a passar continuam marcadas como feitas.
   */
  protected readonly etapas = computed<{ status: StatusContrato; situacao: SituacaoDaEtapa }[]>(() => {
    const c = this.contrato();
    const atual = c?.status ?? 'RASCUNHO';
    if (atual !== 'CANCELADO') {
      const i = CICLO_DO_CONTRATO.indexOf(atual);
      return CICLO_DO_CONTRATO.map((status, j) => ({ status, situacao: j < i ? 'feita' : j === i ? 'atual' : 'pendente' }));
    }
    const alcancadas = (c?.historico ?? []).flatMap((h) => [h.de, h.para]).map((st) => CICLO_DO_CONTRATO.indexOf(st!));
    const ultima = Math.max(0, ...alcancadas);
    return [
      ...CICLO_DO_CONTRATO.slice(0, ultima + 1).map((status) => ({ status, situacao: 'feita' as const })),
      { status: 'CANCELADO' as const, situacao: 'cancelada' as const },
    ];
  });
  protected readonly historicoRecente = computed(() => [...(this.contrato()?.historico ?? [])].reverse());
  protected readonly totais = computed(() => {
    this.valor();
    let mensal = 0;
    let implantacao = 0;
    for (const i of this.itens.getRawValue()) {
      mensal += (i.quantidade || 0) * (i.valorUnitario || 0);
      implantacao += i.valorImplantacao || 0;
    }
    return { mensal, implantacao };
  });
  protected readonly pdf = computed(() => {
    const c = this.contrato();
    return c ? this.api.urlDoPdf(c) : '';
  });

  ngOnInit(): void {
    if (this.sessao.pode('catalogo:ler')) {
      this.catalogoApi.listar(true).subscribe({ next: (l) => this.catalogo.set(l) });
    }
    const empresaId = this.empresaId();
    const id = this.contratoId();
    forkJoin({
      empresa: this.empresasApi.buscar(empresaId),
      contatos: this.empresasApi.contatos(empresaId).listar(),
      modelos: this.modelosApi.listar(),
    }).subscribe({
      next: ({ empresa, contatos, modelos }) => {
        this.empresa.set(empresa);
        this.contatos.set(contatos);
        this.modelos.set(modelos);
        if (id) {
          this.api.buscar(empresaId, id).subscribe({
            next: (c) => this.mostrar(c),
            error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar o contrato.')),
          });
        } else {
          this.novo();
        }
      },
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar a empresa.')),
    });
  }

  /** Item preenchido com o serviço do catálogo; por usuário, a quantidade parte do número de usuários da empresa. */
  protected adicionarDoCatalogo(s: ServicoDoCatalogo): void {
    const usuarios = this.empresa()?.qtdUsuarios;
    this.adicionarItem({
      descricao: s.cobranca === 'POR_USUARIO' ? `${s.nome} (por usuário)` : s.nome,
      quantidade: s.cobranca === 'POR_USUARIO' && usuarios ? usuarios : 1,
      valorUnitario: s.valorMensal,
      valorImplantacao: s.valorImplantacao,
    });
  }

  protected adicionarItem(item?: Partial<{ descricao: string; quantidade: number; valorUnitario: number | null; valorImplantacao: number | null }>): void {
    this.itens.push(
      this.fb.group({
        descricao: this.fb.control(item?.descricao ?? '', Validators.required),
        quantidade: this.fb.control(item?.quantidade ?? 1, [Validators.required, Validators.min(1)]),
        valorUnitario: new FormControl<number | null>(item?.valorUnitario ?? null, [Validators.required, Validators.min(0)]),
        valorImplantacao: new FormControl<number | null>(item?.valorImplantacao ?? null, Validators.min(0)),
      }),
    );
  }

  protected removerItem(i: number): void {
    this.itens.removeAt(i);
  }

  protected trocouModelo(modeloId: string): void {
    this.modelosApi.buscar(modeloId).subscribe({
      next: (m) => this.definirCamposManuais(m.versoes.at(-1)?.variaveisManuais ?? []),
      error: () => this.definirCamposManuais([]),
    });
  }

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.aviso.open('Confira os campos destacados.', 'Ok');
      return;
    }
    const c = this.contrato();
    this.ocupado.set(true);
    (c ? this.api.salvar(c, this.dados()) : this.api.criar(this.empresaId(), this.dados())).subscribe({
      next: (salvo) => {
        this.ocupado.set(false);
        this.aviso.open(c ? 'Rascunho salvo.' : `Rascunho ${salvo.numero} criado.`, 'Ok', { duration: 3000 });
        if (!c) {
          this.router.navigate(['/contratos', salvo.id], { queryParams: { empresaId: this.empresaId() }, replaceUrl: true });
        }
        this.mostrar(salvo);
      },
      error: (e) => this.falhou(e, 'Não foi possível salvar o contrato.'),
    });
  }

  protected enviar(): void {
    this.executar(this.api.acao(this.contrato()!, 'enviar-assinatura'), 'Contrato enviado. O cliente já pode ler e aceitar pelo Smart Cloud.');
  }

  protected reabrir(): void {
    this.motivo
      .abrir({ titulo: 'Reabrir o contrato?', texto: 'O documento enviado deixa de valer e o contrato volta a ser rascunho.', rotulo: 'O que precisa mudar', confirmar: 'Reabrir' })
      .subscribe((m) => this.executar(this.api.acao(this.contrato()!, 'reabrir', m), 'Contrato reaberto como rascunho.'));
  }

  protected cancelar(): void {
    this.motivo
      .abrir({ titulo: 'Cancelar o contrato?', texto: 'O contrato fica cancelado e nada é faturado. Não dá para desfazer.', rotulo: 'Motivo do cancelamento', confirmar: 'Cancelar contrato' })
      .subscribe((m) => this.executar(this.api.acao(this.contrato()!, 'cancelar', m), 'Contrato cancelado.'));
  }

  protected ativar(): void {
    this.executar(this.api.acao(this.contrato()!, 'ativar'), 'Contrato ativo. A empresa passou para o estágio Ativo.');
  }

  private executar(chamada: ReturnType<ContratosApi['acao']>, sucesso: string): void {
    this.ocupado.set(true);
    chamada.subscribe({
      next: (c) => {
        this.ocupado.set(false);
        this.aviso.open(sucesso, 'Ok');
        this.mostrar(c);
      },
      error: (e) => this.falhou(e, 'Não foi possível concluir a ação.'),
    });
  }

  private novo(): void {
    const publicado = this.modelosPublicados()[0];
    const amanha = new Date(Date.now() + 86_400_000);
    const qtd = this.empresa()?.qtdUsuarios ?? 1;
    this.form.patchValue({
      modeloId: publicado?.id ?? '',
      signatarioId: this.signatarios()[0]?.id ?? null,
      vigenciaInicio: amanha.toISOString().slice(0, 10),
    });
    this.adicionarItem({ descricao: 'Plano Essencial (por usuário)', quantidade: qtd });
    if (publicado) this.trocouModelo(publicado.id);
    this.pronto.set(true);
  }

  private mostrar(c: Contrato): void {
    this.contrato.set(c);
    this.itens.clear();
    c.itens.forEach((i) => this.adicionarItem(i));
    this.definirCamposManuais(c.modelo?.variaveisManuais ?? Object.keys(c.variaveisManuais), c.variaveisManuais);
    this.form.patchValue({
      modeloId: c.modelo?.id ?? '',
      signatarioId: c.signatarioId,
      vigenciaInicio: c.vigenciaInicio ?? '',
      vigenciaMeses: c.vigenciaMeses,
      renovacaoAutomatica: c.renovacaoAutomatica,
      indiceReajuste: c.indiceReajuste,
      avisoPrevioDias: c.avisoPrevioDias,
      fidelidadeMeses: c.fidelidadeMeses,
    });
    this.salvo.set(JSON.stringify(this.dados()));
    this.pronto.set(true);
    this.api.preVisualizar(c).subscribe({
      next: (p) => {
        this.pendencias.set(c.status === 'RASCUNHO' ? p.pendencias : []);
        this.previa.set(p.html ? this.sanitizer.bypassSecurityTrustHtml(p.html) : null);
      },
      error: () => this.previa.set(null),
    });
  }

  private definirCamposManuais(nomes: string[], valores: Record<string, string> = {}): void {
    // Grupo dinâmico (os nomes vêm do modelo): tipado como FormGroup genérico para poder tirar e pôr campos.
    const grupo = this.form.controls.variaveisManuais as unknown as FormGroup;
    const atuais = grupo.getRawValue() as Record<string, string>;
    Object.keys(grupo.controls).forEach((k) => grupo.removeControl(k));
    nomes.forEach((n) => grupo.addControl(n, this.fb.control(valores[n] ?? atuais[n] ?? '')));
    this.camposManuais.set(nomes);
  }

  private dados(): DadosContrato {
    const v = this.form.getRawValue();
    return {
      modeloId: v.modeloId,
      signatarioId: v.signatarioId,
      vigenciaInicio: v.vigenciaInicio || null,
      vigenciaMeses: Number(v.vigenciaMeses),
      renovacaoAutomatica: v.renovacaoAutomatica,
      indiceReajuste: v.indiceReajuste,
      avisoPrevioDias: Number(v.avisoPrevioDias),
      fidelidadeMeses: v.fidelidadeMeses ? Number(v.fidelidadeMeses) : null,
      itens: v.itens.map((i) => ({
        descricao: i.descricao,
        quantidade: Number(i.quantidade),
        valorUnitario: Number(i.valorUnitario ?? 0),
        valorImplantacao: i.valorImplantacao == null || (i.valorImplantacao as unknown) === '' ? null : Number(i.valorImplantacao),
      })),
      variaveisManuais: v.variaveisManuais as Record<string, string>,
    };
  }

  private falhou(e: unknown, padrao: string): void {
    this.ocupado.set(false);
    const lista = pendenciasDoErro(e);
    if (lista.length) {
      this.pendencias.set(lista);
      this.aviso.open('O contrato tem pendências. Veja a lista ao lado.', 'Ok');
    } else {
      this.aviso.open(mensagemDeErro(e, padrao), 'Ok');
    }
  }
}
