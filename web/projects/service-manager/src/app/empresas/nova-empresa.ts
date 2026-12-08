import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import {
  DadosCadastrais,
  EmpresasApi,
  ErroDeCampo,
  FormularioEmpresa,
  documentoValido,
  mensagemDeErro,
  Icone,
} from '@performa/shared';

/** Nova empresa: digita o CNPJ, busca na Receita e o cadastro se preenche. */
@Component({
  selector: 'app-nova-empresa',
  imports: [Icone, ReactiveFormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatInputModule, FormularioEmpresa],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav class="trilha" aria-label="Você está em"><a routerLink="/empresas">Empresas</a> / Nova empresa</nav>
    <h1><pf-icone nome="empresa" />Nova empresa</h1>

    <section class="cartao documento" aria-labelledby="titulo-documento">
      <h2 id="titulo-documento">Documento</h2>
      <div class="linha">
        <mat-form-field>
          <mat-label>CNPJ ou CPF</mat-label>
          <input matInput id="documento" [formControl]="documento" inputmode="numeric" autocomplete="off" required
                 (keydown.enter)="$event.preventDefault(); buscar()" />
          <mat-hint>Com ou sem pontuação. Para CNPJ, buscamos os dados na Receita.</mat-hint>
          <mat-error>Documento inválido. Confira os números.</mat-error>
        </mat-form-field>
        <button mat-stroked-button type="button" (click)="buscar()" [disabled]="buscando() || !ehCnpj()">
          {{ buscando() ? 'Buscando…' : 'Buscar dados do CNPJ' }}
        </button>
      </div>
      @if (aviso()) {
        <p class="aviso" role="status">{{ aviso() }}</p>
      }
    </section>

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
  `,
  styles: `
    .trilha { margin-bottom: 8px; color: var(--ink-2); font-size: .875rem; }
    .trilha a { color: var(--brand-dark); }
    .documento { margin-bottom: 16px; padding: 16px 20px; }
    .documento h2 { margin: 0 0 8px; font-size: 1rem; }
    .linha { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-start; }
    .linha mat-form-field { flex: 1 1 260px; max-width: 360px; }
    .linha button { margin-top: 8px; }
    .aviso { margin: 8px 0 0; color: var(--ink-2); }
  `,
})
export class NovaEmpresa {
  private readonly api = inject(EmpresasApi);
  protected readonly router = inject(Router);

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

  protected ehCnpj(): boolean {
    return this.documento.value.replace(/\D/g, '').length === 14;
  }

  protected buscar(): void {
    this.documento.markAsTouched();
    if (this.documento.invalid || !this.ehCnpj()) return;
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
      },
      error: (e) => {
        this.buscando.set(false);
        this.aviso.set(mensagemDeErro(e, 'Não foi possível buscar o CNPJ agora. Preencha os dados à mão.'));
      },
    });
  }

  protected cadastrar(dados: DadosCadastrais): void {
    this.enviando.set(true);
    this.erro.set(null);
    this.api.criar({ documento: this.documento.value, ...dados }).subscribe({
      next: (e) => this.router.navigate(['/empresas', e.id]),
      error: (e) => {
        this.enviando.set(false);
        this.erro.set(mensagemDeErro(e, 'Não foi possível cadastrar a empresa.'));
      },
    });
  }
}
