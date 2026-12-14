import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatSnackBar } from '@angular/material/snack-bar';
import {
  ConsultasApi,
  DadosCadastrais,
  Empresa,
  EmpresasApi,
  FormularioEmpresa,
  alertaDeSituacao,
  aplicarDadosDaReceita,
  formatarDocumento,
  mensagemDeErro,
  Icone,
  Trilha,
  TopoFixo,
} from '@performa/shared';

@Component({
  selector: 'app-editar-empresa',
  imports: [TopoFixo, Trilha, Icone, MatButtonModule, FormularioEmpresa],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (empresa(); as e) {
      <div pfTopoFixo>
        <pf-trilha [itens]="[{ rotulo: 'Empresas', rota: '/empresas' }, { rotulo: e.razaoSocial, rota: ['/empresas', e.id] }, { rotulo: 'Editar cadastro' }]" />
        <h1><pf-icone nome="empresa" />Editar cadastro</h1>
      </div>
      <div class="doc">
        <span>{{ e.tipoPessoa === 'PJ' ? 'CNPJ' : 'CPF' }} {{ doc(e.documento) }} (não muda depois do cadastro)</span>
        @if (e.tipoPessoa === 'PJ') {
          <button matButton="outlined" type="button" (click)="atualizarComReceita(e)" [disabled]="buscando()">
            {{ buscando() ? 'Buscando…' : 'Atualizar com a Receita' }}
          </button>
        }
      </div>
      @if (avisoReceita()) {
        <p class="aviso" role="status" [class.atencao]="avisoReceita()!.includes('Atenção')">{{ avisoReceita() }}</p>
      }
      <pf-formulario-empresa
        [valorInicial]="valor()"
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
    .doc { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px 16px;
      margin: -8px 0 16px; color: var(--ink-2); }
    .aviso { padding: 12px; border-radius: 10px; background: var(--bg-alt); color: var(--ink); margin: 0 0 16px; }
    .aviso.atencao { background: var(--atencao-bg); color: var(--atencao); }
  `,
})
export class EditarEmpresa implements OnInit {
  readonly id = input.required<string>();
  private readonly api = inject(EmpresasApi);
  private readonly consultas = inject(ConsultasApi);
  private readonly router = inject(Router);
  private readonly aviso = inject(MatSnackBar);
  protected readonly empresa = signal<Empresa | null>(null);
  /** O que o formulário mostra: o cadastro salvo ou, depois de "Atualizar com a Receita", o cadastro com os dados dela. */
  protected readonly valor = signal<DadosCadastrais | null>(null);
  protected readonly buscando = signal(false);
  protected readonly avisoReceita = signal<string | null>(null);
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  protected readonly doc = formatarDocumento;

  ngOnInit(): void {
    this.api.buscar(this.id()).subscribe({
      next: (e) => {
        this.empresa.set(e);
        this.valor.set(e);
      },
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar a empresa.')),
    });
  }

  /** Traz razão social, nome fantasia, porte e sede da Receita para o formulário. Só vale depois de salvar. */
  protected atualizarComReceita(e: Empresa): void {
    this.buscando.set(true);
    this.avisoReceita.set(null);
    this.consultas.cnpj(e.documento).subscribe({
      next: (d) => {
        this.buscando.set(false);
        const r = aplicarDadosDaReceita(d, e);
        const fonte = d.fonte ? ` (via ${d.fonte})` : '';
        const situacao = alertaDeSituacao(d);
        if (!r.mudou.length) {
          this.avisoReceita.set(`O cadastro já está igual ao da Receita${fonte}. ${situacao}`.trim());
          return;
        }
        this.valor.set(r.dados);
        this.avisoReceita.set(
          `Trouxemos da Receita${fonte}: ${juntar(r.mudou)}. Confira e clique em Salvar alterações. ${situacao}`.trim(),
        );
      },
      error: (err) => {
        this.buscando.set(false);
        this.avisoReceita.set(mensagemDeErro(err, 'Não foi possível consultar a Receita agora. Tente de novo em instantes.'));
      },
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

function juntar(itens: string[]): string {
  return itens.length < 2 ? (itens[0] ?? '') : `${itens.slice(0, -1).join(', ')} e ${itens[itens.length - 1]}`;
}
