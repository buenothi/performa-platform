import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { EmpresasApi, SEGMENTOS, Segmento } from './empresas-api';

@Component({
  selector: 'app-nova-empresa',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>Nova empresa</h1>
    <form class="cartao" [formGroup]="form" (ngSubmit)="salvar()" novalidate>
      @if (erro()) {
        <p class="alerta" role="alert">{{ erro() }}</p>
      }

      <label for="documento">CNPJ ou CPF</label>
      <input id="documento" formControlName="documento" inputmode="numeric" autocomplete="off"
             [attr.aria-invalid]="invalido('documento')" aria-describedby="documento-ajuda" />
      <small id="documento-ajuda">Só números ou com pontuação, como preferir.</small>

      <label for="razaoSocial">Razão social (ou nome, para pessoa física)</label>
      <input id="razaoSocial" formControlName="razaoSocial" [attr.aria-invalid]="invalido('razaoSocial')" />

      <label for="nomeFantasia">Nome fantasia <span class="opcional">(opcional)</span></label>
      <input id="nomeFantasia" formControlName="nomeFantasia" />

      <label for="segmento">Segmento <span class="opcional">(opcional)</span></label>
      <select id="segmento" formControlName="segmento">
        <option [ngValue]="null">Não informado</option>
        @for (s of segmentos; track s[0]) {
          <option [ngValue]="s[0]">{{ s[1] }}</option>
        }
      </select>

      <label for="qtdUsuarios">Quantidade de usuários <span class="opcional">(opcional)</span></label>
      <input id="qtdUsuarios" type="number" min="0" formControlName="qtdUsuarios" />

      <div class="acoes">
        <a routerLink="/empresas">Cancelar</a>
        <button class="botao" type="submit" [disabled]="enviando()">
          {{ enviando() ? 'Salvando…' : 'Cadastrar empresa' }}
        </button>
      </div>
    </form>
  `,
  styles: `
    form { max-width: 560px; }
    small { color: var(--ink-2); }
    .opcional { font-weight: 400; color: var(--ink-2); }
    .acoes { display: flex; gap: 16px; align-items: center; justify-content: flex-end; margin-top: 24px; }
    .acoes a { color: var(--ink-2); }
    input[aria-invalid='true'] { border-color: var(--perigo); }
  `,
})
export class NovaEmpresa {
  private readonly api = inject(EmpresasApi);
  private readonly router = inject(Router);

  protected readonly segmentos = Object.entries(SEGMENTOS) as [Segmento, string][];
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);

  protected readonly form = inject(FormBuilder).group({
    documento: ['', [Validators.required]],
    razaoSocial: ['', [Validators.required, Validators.maxLength(200)]],
    nomeFantasia: ['', [Validators.maxLength(200)]],
    segmento: [null as Segmento | null],
    qtdUsuarios: [null as number | null, [Validators.min(0)]],
  });

  protected invalido(campo: string): boolean {
    const c = this.form.get(campo);
    return !!c && c.invalid && (c.touched || c.dirty);
  }

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.erro.set('Preencha o documento e a razão social.');
      return;
    }
    this.enviando.set(true);
    this.erro.set(null);
    const v = this.form.getRawValue();
    this.api
      .criar({
        documento: v.documento ?? '',
        razaoSocial: v.razaoSocial ?? '',
        nomeFantasia: v.nomeFantasia || null,
        segmento: v.segmento,
        qtdUsuarios: v.qtdUsuarios,
      })
      .subscribe({
        next: () => this.router.navigateByUrl('/empresas'),
        error: (e: HttpErrorResponse) => {
          this.enviando.set(false);
          // O core-api responde Problem Details (RFC 9457); o "detail" já vem em português.
          this.erro.set(e.error?.detail ?? 'Não foi possível cadastrar a empresa.');
        },
      });
  }
}
