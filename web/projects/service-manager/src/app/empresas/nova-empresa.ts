import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, Router } from '@angular/router';
import { catchError, of, switchMap } from 'rxjs';
import {
  DadosCadastrais,
  EmpresasApi,
  ErroDeCampo,
  FormularioEmpresa,
  documentoValido,
  Lead,
  VendasApi,
  mensagemDeErro,
  origemDoCanal,
  Icone,
  Trilha,
} from '@performa/shared';

/**
 * Nova empresa em dois passos: primeiro só o documento. Com CNPJ, a busca na Receita preenche o cadastro;
 * com CPF, ou se a pessoa preferir, o formulário abre em branco ("Preencher à mão").
 */
@Component({
  selector: 'app-nova-empresa',
  imports: [Trilha, Icone, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, FormularioEmpresa],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <pf-trilha [itens]="[{ rotulo: 'Empresas', rota: '/empresas' }, { rotulo: 'Nova empresa' }]" />
    <h1><pf-icone nome="empresa" />Nova empresa</h1>
    @if (lead(); as l) {
      <p class="origem" role="note">
        Convertendo o lead <strong>{{ l.nome }}</strong>{{ l.empresa ? ' (' + l.empresa + ')' : '' }}.
        Ao cadastrar, o lead fica como Ganho e a pessoa entra como contato focal.
      </p>
    }

    <section class="cartao documento" aria-labelledby="titulo-documento">
      <h2 id="titulo-documento">Documento</h2>
      <div class="linha">
        <mat-form-field>
          <mat-label>CNPJ ou CPF</mat-label>
          <input matInput id="documento" [formControl]="documento" inputmode="numeric" autocomplete="off" required
                 (keydown.enter)="$event.preventDefault(); continuar()" />
          <mat-hint>Com ou sem pontuação. Para CNPJ, buscamos os dados na Receita.</mat-hint>
          <mat-error>Documento inválido. Confira os números.</mat-error>
        </mat-form-field>
        <!-- Botão principal até o cadastro abrir; depois o principal é "Cadastrar empresa", e este vira contorno. -->
        <button [matButton]="formularioAberto() ? 'outlined' : 'filled'" type="button" (click)="continuar()" [disabled]="buscando()">
          {{ buscando() ? 'Buscando…' : ehCnpj() ? 'Buscar dados do CNPJ' : 'Continuar' }}
        </button>
        @if (!formularioAberto() && ehCnpj()) {
          <button mat-button type="button" (click)="abrirFormulario()">Preencher à mão</button>
        }
      </div>
      @if (aviso()) {
        <p class="aviso" role="status">{{ aviso() }}</p>
      }
    </section>

    @if (formularioAberto()) {
    <pf-formulario-empresa
      [valorInicial]="sugestao()"
      [timePerforma]="true"
      [enviando]="enviando()"
      [erro]="erro()"
      [errosExternos]="errosDoDocumento()"
      rotuloSalvar="Cadastrar empresa"
      (tentouSalvar)="documento.markAsTouched()"
      (salvar)="cadastrar($event)"
      (cancelar)="router.navigateByUrl('/empresas')" />
    } @else {
      <p class="passo">Depois do documento, você confere e completa o cadastro.</p>
    }
  `,
  styles: `
    .documento { margin-bottom: 16px; padding: 16px 20px; }
    .documento h2 { margin: 0 0 8px; font-size: 1rem; }
    .linha { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-start; }
    .linha mat-form-field { flex: 1 1 260px; max-width: 360px; }
    .linha button { margin-top: 8px; }
    .aviso { margin: 8px 0 0; color: var(--ink-2); }
    .passo { margin: 0; color: var(--ink-2); }
    .origem { margin: 0 0 16px; padding: 12px 16px; border-radius: 10px; background: var(--brand-claro); }
  `,
})
export class NovaEmpresa {
  private readonly api = inject(EmpresasApi);
  private readonly vendas = inject(VendasApi);
  protected readonly router = inject(Router);
  /** Lead do funil que está virando cliente (?lead=...), vindo de Vendas. */
  protected readonly lead = signal<Lead | null>(null);

  protected readonly documento = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, (c) => (documentoValido(c.value) ? null : { documento: true })],
  });
  /** O documento fica fora do formulário da empresa, mas entra no mesmo resumo de erros. */
  private readonly statusDocumento = toSignal(this.documento.statusChanges, { initialValue: this.documento.status });
  protected readonly errosDoDocumento = computed<ErroDeCampo[]>(() =>
    this.statusDocumento() === 'INVALID' ? [{ rotulo: 'CNPJ ou CPF', id: 'documento' }] : [],
  );
  protected readonly sugestao = signal<DadosCadastrais | null>(null);
  protected readonly buscando = signal(false);
  protected readonly enviando = signal(false);
  protected readonly aviso = signal<string | null>(null);
  protected readonly erro = signal<string | null>(null);
  /** O cadastro só aparece depois do documento (busca feita, CPF informado ou "Preencher à mão"). */
  protected readonly formularioAberto = signal(false);

  constructor() {
    const leadId = inject(ActivatedRoute).snapshot.queryParamMap.get('lead');
    if (leadId) {
      this.vendas.lead(leadId).subscribe({
        next: (l) => {
          this.lead.set(l);
          if (l.documento) {
            this.documento.setValue(l.documento);
            this.continuar();
          }
        },
        error: () => this.aviso.set('Não foi possível abrir o lead; cadastre a empresa normalmente.'),
      });
    }
  }

  /** Completa a sugestão com o que o lead já tem: o nome (da empresa ou da pessoa) e a origem (canal do funil). */
  private comLead(d: DadosCadastrais | null): DadosCadastrais | null {
    const l = this.lead();
    if (!l) return d;
    const base: DadosCadastrais = d ?? {
      razaoSocial: '', nomeFantasia: null, inscricaoEstadual: null, inscricaoMunicipal: null, segmento: null,
      porte: null, qtdUsuarios: null, origem: null, enderecos: [],
    };
    return { ...base, razaoSocial: base.razaoSocial || l.empresa || l.nome, origem: base.origem ?? origemDoCanal(l.canal) };
  }

  protected ehCnpj(): boolean {
    return this.documento.value.replace(/\D/g, '').length === 14;
  }

  protected continuar(): void {
    this.documento.markAsTouched();
    if (this.documento.invalid) return;
    if (this.ehCnpj()) {
      this.buscar();
    } else {
      this.abrirFormulario();
    }
  }

  protected abrirFormulario(): void {
    this.sugestao.set(this.comLead(this.sugestao()));
    this.formularioAberto.set(true);
    // Leva o foco ao primeiro campo do cadastro, que acabou de aparecer.
    setTimeout(() => document.querySelector<HTMLElement>('pf-formulario-empresa input')?.focus());
  }

  private buscar(): void {
    this.buscando.set(true);
    this.aviso.set(null);
    this.api.consultarCnpj(this.documento.value).subscribe({
      next: (d) => {
        this.buscando.set(false);
        const e = d.endereco;
        this.sugestao.set({
          razaoSocial: d.razaoSocial ?? '',
          nomeFantasia: d.nomeFantasia,
          inscricaoEstadual: null,
          inscricaoMunicipal: null,
          segmento: null,
          porte: d.porte,
          qtdUsuarios: null,
          origem: null,
          enderecos: e?.cep
            ? [
                {
                  tipo: 'SEDE',
                  cep: e.cep,
                  logradouro: e.logradouro ?? '',
                  numero: e.numero ?? '',
                  complemento: e.complemento,
                  bairro: e.bairro,
                  municipio: e.municipio ?? '',
                  codigoIbge: e.codigoIbge,
                  uf: e.uf ?? '',
                },
              ]
            : [],
        });
        const situacao = d.situacaoCadastral && d.situacaoCadastral !== 'ATIVA' ? ` Atenção: situação ${d.situacaoCadastral} na Receita.` : '';
        this.aviso.set(`Dados preenchidos com o cadastro da Receita. Confira e complete.${situacao}`);
        this.abrirFormulario();
      },
      error: (e) => {
        this.buscando.set(false);
        this.aviso.set(mensagemDeErro(e, 'Não foi possível buscar o CNPJ agora. Preencha os dados à mão.'));
        this.abrirFormulario();
      },
    });
  }

  protected cadastrar(dados: DadosCadastrais): void {
    this.enviando.set(true);
    this.erro.set(null);
    const l = this.lead();
    this.api
      .criar({ documento: this.documento.value, ...dados })
      .pipe(
        // Vindo de um lead: liga o lead à empresa (fica Ganho) e traz a pessoa como contato focal. Se um desses
        // passos falhar, a empresa já existe e segue para a ficha; o contato pode ser cadastrado à mão.
        switchMap((e) =>
          !l
            ? of(e)
            : this.vendas.converter(l.id, e.id).pipe(
                switchMap(() =>
                  this.api.contatos(e.id).criar({
                    nome: l.nome, cpf: null, email: l.email, telefone: l.telefone, whatsapp: l.whatsapp,
                    cargo: l.cargo, papeis: ['FOCAL'], consentimentoComunicacao: false,
                  }),
                ),
                catchError(() => of(null)),
                switchMap(() => of(e)),
              ),
        ),
      )
      .subscribe({
      next: (e) => this.router.navigate(['/empresas', e.id]),
      error: (e) => {
        this.enviando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível cadastrar a empresa.'));
      },
    });
  }
}
