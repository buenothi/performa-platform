import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Contrato, INDICES, formatarMoeda } from '@performa/shared';

/**
 * Dados do contrato fora de rascunho, como leitura (rótulo e valor), no lugar do formulário travado:
 * um formulário desabilitado parece editável e quebrado.
 */
@Component({
  selector: 'app-contrato-leitura',
  imports: [DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { role: 'region', 'aria-label': 'Dados do contrato', class: 'leitura' },
  template: `
      <h2>Modelo e signatário</h2>
      <dl>
        <dt>Modelo</dt><dd>{{ modelo() }}</dd>
        <dt>Quem assina</dt><dd>{{ signatario() }}</dd>
      </dl>

      <h2>Itens</h2>
      <div class="tabela-itens">
        <table>
          <caption class="sr">Itens do contrato</caption>
          <thead><tr><th scope="col">Descrição</th><th scope="col" class="numero">Qtd.</th><th scope="col" class="numero">Mensal por unidade</th><th scope="col" class="numero">Implantação</th></tr></thead>
          <tbody>
            @for (i of c().itens; track $index) {
              <tr><td>{{ i.descricao }}</td><td class="numero">{{ i.quantidade }}</td><td class="numero">{{ moeda(i.valorUnitario) }}</td><td class="numero">{{ i.valorImplantacao ? moeda(i.valorImplantacao) : '—' }}</td></tr>
            }
          </tbody>
        </table>
      </div>
      <p class="totais">Mensal <strong>{{ moeda(totais().mensal) }}</strong> · Implantação <strong>{{ moeda(totais().implantacao) }}</strong></p>

      <h2>Condições</h2>
      <dl>
        <dt>Início da vigência</dt><dd>{{ c().vigenciaInicio ? (c().vigenciaInicio | date: 'dd/MM/yyyy') : '—' }}</dd>
        <dt>Vigência</dt><dd>{{ c().vigenciaMeses }} meses{{ c().renovacaoAutomatica ? ', renova automaticamente' : ', sem renovação automática' }}</dd>
        <dt>Reajuste</dt><dd>{{ rotuloIndice[c().indiceReajuste] ?? c().indiceReajuste }}</dd>
        <dt>Aviso prévio</dt><dd>{{ c().avisoPrevioDias }} dias</dd>
        <dt>Fidelidade</dt><dd>{{ c().fidelidadeMeses ? c().fidelidadeMeses + ' meses' : 'Sem fidelidade' }}</dd>
      </dl>

      @if (camposManuais().length) {
        <h2>Campos do modelo</h2>
        <dl>
          @for (nome of camposManuais(); track nome) {
            <dt>{{ nome.replaceAll('_', ' ') }}</dt><dd>{{ c().variaveisManuais[nome] || '—' }}</dd>
          }
        </dl>
      }
  `,
  styles: `
    :host { display: block; }
    h2 { font-size: 1.05rem; margin: 20px 0 8px; }
    h2:first-child { margin-top: 0; }
    dl { display: grid; grid-template-columns: minmax(140px, max-content) 1fr; gap: 8px 16px; margin: 0; }
    dt { color: var(--ink-2); }
    dd { margin: 0; }
    .tabela-itens { overflow-x: auto; }
    table { width: 100%; border-spacing: 0; }
    th, td { text-align: left; padding: 8px; border-bottom: 1px solid var(--line); }
    th { color: var(--ink-2); font-size: .8125rem; }
    .numero { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
    .totais { margin: 8px 0 0; text-align: right; }
    @media (max-width: 640px) {
      dl { grid-template-columns: 1fr; gap: 0; }
      dd { margin-bottom: 8px; }
    }
  `,
})
export class ContratoLeitura {
  readonly contrato = input.required<Contrato>();
  /** Nome de quem assina, já resolvido pela página (vem dos contatos da empresa). */
  readonly signatario = input.required<string>();
  readonly camposManuais = input<string[]>([]);

  protected readonly c = this.contrato;
  protected readonly moeda = formatarMoeda;
  protected readonly rotuloIndice: Record<string, string> = INDICES;
  protected readonly modelo = computed(() => {
    const m = this.contrato().modelo;
    return m ? `${m.nome}, versão ${m.versao}` : '—';
  });
  protected readonly totais = computed(() => {
    let mensal = 0;
    let implantacao = 0;
    for (const i of this.contrato().itens) {
      mensal += (i.quantidade || 0) * (i.valorUnitario || 0);
      implantacao += i.valorImplantacao || 0;
    }
    return { mensal, implantacao };
  });
}
