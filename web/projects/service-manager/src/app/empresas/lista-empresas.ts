import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Sessao, formatarDocumento } from '@performa/shared';
import { ESTAGIOS, Empresa, EmpresasApi, SEGMENTOS } from './empresas-api';

@Component({
  selector: 'app-lista-empresas',
  imports: [RouterLink, DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="cabecalho">
      <h1>Empresas</h1>
      @if (sessao.pode('clientes:criar')) {
        <a class="botao" routerLink="/empresas/nova">Nova empresa</a>
      }
    </div>

    @switch (estado()) {
      @case ('carregando') {
        <p aria-live="polite">Carregando empresas…</p>
      }
      @case ('erro') {
        <p class="alerta" role="alert">Não foi possível carregar as empresas. Tente de novo em instantes.</p>
      }
      @default {
        @if (empresas().length === 0) {
          <div class="cartao vazio">
            <p>Nenhuma empresa cadastrada ainda.</p>
          </div>
        } @else {
          <div class="cartao tabela">
            <table>
              <caption class="sr">Empresas cadastradas</caption>
              <thead>
                <tr>
                  <th scope="col">Razão social</th>
                  <th scope="col">Documento</th>
                  <th scope="col">Segmento</th>
                  <th scope="col">Estágio</th>
                  <th scope="col">Cadastro</th>
                </tr>
              </thead>
              <tbody>
                @for (e of empresas(); track e.id) {
                  <tr>
                    <td>
                      {{ e.razaoSocial }}
                      @if (e.nomeFantasia) { <span class="fantasia">{{ e.nomeFantasia }}</span> }
                    </td>
                    <td class="mono">{{ documento(e.documento) }}</td>
                    <td>{{ e.segmento ? segmentos[e.segmento] : '—' }}</td>
                    <td><span class="estagio">{{ estagios[e.estagio] }}</span></td>
                    <td>{{ e.criadoEm | date: 'dd/MM/yyyy' }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
      }
    }
  `,
  styles: `
    .cabecalho { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; margin-bottom: 16px; }
    .cabecalho h1 { margin: 0; }
    .vazio { text-align: center; color: var(--ink-2); }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; }
    th, td { padding: 12px 16px; text-align: left; border-bottom: 1px solid var(--line); vertical-align: top; }
    th { font-size: .875rem; color: var(--ink-2); }
    tbody tr:last-child td { border-bottom: 0; }
    .fantasia { display: block; font-size: .875rem; color: var(--ink-2); }
    .mono { font-variant-numeric: tabular-nums; white-space: nowrap; }
    .estagio { padding: 2px 10px; border-radius: 999px; background: var(--bg-alt); font-size: .875rem; }
    .sr { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
  `,
})
export class ListaEmpresas {
  protected readonly sessao = inject(Sessao);
  protected readonly empresas = signal<Empresa[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly segmentos = SEGMENTOS;
  protected readonly estagios = ESTAGIOS;
  protected readonly documento = formatarDocumento;

  constructor() {
    inject(EmpresasApi)
      .listar()
      .subscribe({
        next: (lista) => {
          this.empresas.set(lista);
          this.estado.set('ok');
        },
        error: () => this.estado.set('erro'),
      });
  }
}
