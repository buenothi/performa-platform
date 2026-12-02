import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { formatarDocumento } from '@performa/shared';

interface MinhaEmpresaResposta {
  id: string;
  documento: string;
  razaoSocial: string;
  nomeFantasia: string | null;
  estagio: string;
}

@Component({
  selector: 'app-minha-empresa',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>Minha empresa</h1>
    @switch (estado()) {
      @case ('carregando') {
        <p aria-live="polite">Carregando…</p>
      }
      @case ('erro') {
        <p class="alerta" role="alert">Não foi possível carregar os dados da sua empresa.</p>
      }
      @default {
        @if (empresa(); as e) {
          <dl class="cartao">
            <div><dt>Razão social</dt><dd>{{ e.razaoSocial }}</dd></div>
            @if (e.nomeFantasia) {
              <div><dt>Nome fantasia</dt><dd>{{ e.nomeFantasia }}</dd></div>
            }
            <div><dt>Documento</dt><dd>{{ documento(e.documento) }}</dd></div>
          </dl>
          <p class="nota">Para alterar estes dados, fale com o time da Performa.</p>
        }
      }
    }
  `,
  styles: `
    dl { display: grid; gap: 16px; margin: 0; max-width: 560px; }
    dt { font-size: .875rem; color: var(--ink-2); }
    dd { margin: 0; font-weight: 600; }
    .nota { color: var(--ink-2); }
  `,
})
export class MinhaEmpresa {
  protected readonly empresa = signal<MinhaEmpresaResposta | null>(null);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly documento = formatarDocumento;

  constructor() {
    inject(HttpClient)
      .get<MinhaEmpresaResposta>('/api/v1/minha-empresa')
      .subscribe({
        next: (e) => {
          this.empresa.set(e);
          this.estado.set('ok');
        },
        error: () => this.estado.set('erro'),
      });
  }
}
