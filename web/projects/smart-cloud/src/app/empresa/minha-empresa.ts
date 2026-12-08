import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router } from '@angular/router';
import {
  DadosCadastrais,
  Empresa,
  FormularioEmpresa,
  MinhaEmpresaApi,
  PORTES,
  SEGMENTOS,
  Sessao,
  formatarCep,
  formatarDocumento,
  mensagemDeErro,
  Icone,
} from '@performa/shared';

/** "Complete seu cadastro": o cliente edita a ficha da própria empresa (menos a origem, que é interna). */
@Component({
  selector: 'app-minha-empresa',
  imports: [Icone, FormularioEmpresa],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1><pf-icone nome="empresa" />Minha empresa</h1>
    @if (empresa(); as e) {
      <p class="doc">{{ e.tipoPessoa === 'PJ' ? 'CNPJ' : 'CPF' }} {{ doc(e.documento) }}</p>
      @if (podeEditar()) {
        <pf-formulario-empresa
          [valorInicial]="e"
          [enviando]="enviando()"
          [erro]="erro()"
          rotuloSalvar="Salvar e continuar"
          (salvar)="salvar(e, $event)"
          (cancelar)="router.navigateByUrl('/')" />
      } @else {
        <dl class="cartao">
          <div><dt>Razão social</dt><dd>{{ e.razaoSocial }}</dd></div>
          @if (e.nomeFantasia) { <div><dt>Nome fantasia</dt><dd>{{ e.nomeFantasia }}</dd></div> }
          <div><dt>Segmento</dt><dd>{{ e.segmento ? segmentos[e.segmento] : 'Não informado' }}</dd></div>
          <div><dt>Porte</dt><dd>{{ e.porte ? portes[e.porte] : 'Não informado' }}</dd></div>
          @for (end of e.enderecos; track end.tipo) {
            <div>
              <dt>{{ end.tipo === 'SEDE' ? 'Sede' : end.tipo === 'COBRANCA' ? 'Cobrança' : 'Entrega' }}</dt>
              <dd>{{ end.logradouro }}, {{ end.numero }} · {{ end.municipio }}/{{ end.uf }} · CEP {{ cep(end.cep) }}</dd>
            </div>
          }
        </dl>
        <p class="nota">Para alterar estes dados, fale com quem administra a conta da sua empresa.</p>
      }
    } @else if (erro()) {
      <p class="alerta" role="alert">{{ erro() }}</p>
    } @else {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando"></div>
    }
  `,
  styles: `
    .doc { margin: -8px 0 16px; color: var(--ink-2); }
    dl { display: grid; gap: 16px; margin: 0; }
    dt { font-size: .875rem; color: var(--ink-2); }
    dd { margin: 0; font-weight: 600; }
    .nota { color: var(--ink-2); }
  `,
})
export class MinhaEmpresa {
  private readonly api = inject(MinhaEmpresaApi);
  private readonly sessao = inject(Sessao);
  private readonly aviso = inject(MatSnackBar);
  protected readonly router = inject(Router);
  protected readonly empresa = signal<Empresa | null>(null);
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly podeEditar = computed(() => this.sessao.pode('minha-empresa:editar'));
  protected readonly segmentos: Record<string, string> = SEGMENTOS;
  protected readonly portes: Record<string, string> = PORTES;
  protected readonly doc = formatarDocumento;
  protected readonly cep = formatarCep;

  constructor() {
    this.api.buscar().subscribe({
      next: (e) => this.empresa.set(e),
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar os dados da sua empresa.')),
    });
  }

  protected salvar(e: Empresa, dados: DadosCadastrais): void {
    this.enviando.set(true);
    this.erro.set(null);
    this.api.atualizar(e.versao, dados).subscribe({
      next: () => {
        this.aviso.open('Dados da empresa salvos.', 'Ok');
        this.router.navigateByUrl('/');
      },
      error: (err) => {
        this.enviando.set(false);
        this.erro.set(mensagemDeErro(err, 'Não foi possível salvar. Tente de novo.'));
      },
    });
  }
}
