import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { DadosCadastrais, Empresa, EmpresasApi, FormularioEmpresa, formatarDocumento, mensagemDeErro, Icone, Trilha } from '@performa/shared';

@Component({
  selector: 'app-editar-empresa',
  imports: [Trilha, Icone, FormularioEmpresa],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (empresa(); as e) {
      <pf-trilha [itens]="[{ rotulo: 'Empresas', rota: '/empresas' }, { rotulo: e.razaoSocial, rota: ['/empresas', e.id] }, { rotulo: 'Editar cadastro' }]" />
      <h1><pf-icone nome="empresa" />Editar cadastro</h1>
      <p class="doc">{{ e.tipoPessoa === 'PJ' ? 'CNPJ' : 'CPF' }} {{ doc(e.documento) }} (não muda depois do cadastro)</p>
      <pf-formulario-empresa
        [valorInicial]="e"
        [timePerforma]="true"
        [enviando]="enviando()"
        [erro]="erro()"
        rotuloSalvar="Salvar alterações"
        (salvar)="salvar(e, $event)"
        (cancelar)="voltar(e.id)" />
    } @else if (erro()) {
      <p class="alerta" role="alert">{{ erro() }}</p>
    } @else {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando"></div>
    }
  `,
  styles: `
    .doc { margin: -8px 0 16px; color: var(--ink-2); }
  `,
})
export class EditarEmpresa implements OnInit {
  readonly id = input.required<string>();
  private readonly api = inject(EmpresasApi);
  private readonly router = inject(Router);
  private readonly aviso = inject(MatSnackBar);
  protected readonly empresa = signal<Empresa | null>(null);
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly doc = formatarDocumento;

  ngOnInit(): void {
    this.api.buscar(this.id()).subscribe({
      next: (e) => this.empresa.set(e),
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar a empresa.')),
    });
  }

  protected salvar(e: Empresa, dados: DadosCadastrais): void {
    this.enviando.set(true);
    this.erro.set(null);
    this.api.atualizar(e.id, e.versao, dados).subscribe({
      next: () => {
        this.aviso.open('Cadastro atualizado.', 'Ok');
        this.voltar(e.id);
      },
      error: (err) => {
        this.enviando.set(false);
        this.erro.set(mensagemDeErro(err, 'Não foi possível salvar.'));
      },
    });
  }

  protected voltar(id: string): void {
    this.router.navigate(['/empresas', id]);
  }
}
