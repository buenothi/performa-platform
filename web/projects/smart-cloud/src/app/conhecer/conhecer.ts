import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { CapturaApi, mascaraDeWhatsapp, utmDoEndereco } from '@performa/shared';

/**
 * Página pública de captura de leads (link da bio, dos posts e dos anúncios). Sem login e sem a moldura do portal:
 * pede o mínimo (nome, WhatsApp e e-mail opcional) e manda junto os UTMs do link. O lead cai no funil do Service
 * Manager, com o responsável da vez no rodízio.
 */
@Component({
  selector: 'app-conhecer',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="pagina">
      <header class="topo">
        <img src="logo-performa.png" alt="Performa Cloud Services" width="160" height="53" />
      </header>

      <section class="cartao" aria-labelledby="titulo">
        @if (enviado(); as nome) {
          <div class="pronto" role="status">
            <div class="marca" aria-hidden="true">✓</div>
            <h1 id="titulo">Pronto, {{ nome }}!</h1>
            <p>Recebemos seus dados. Uma pessoa do nosso time vai chamar você no WhatsApp.</p>
          </div>
        } @else {
          <h1 id="titulo">Fale com a Performa</h1>
          <p class="sub">
            Deixe seu nome e WhatsApp. Um especialista chama você para entender o que a sua empresa
            precisa.
          </p>
          <ul class="beneficios">
            <li>Atendimento no WhatsApp com inteligência artificial</li>
            <li>Automação de processos e integrações</li>
            <li>Telefonia em nuvem para o seu time</li>
          </ul>

          <form [formGroup]="form" (ngSubmit)="enviar()" novalidate>
            @if (erro()) {
              <p class="alerta" role="alert">{{ erro() }}</p>
            }
            <mat-form-field>
              <mat-label>Seu nome</mat-label>
              <input matInput formControlName="nome" autocomplete="name" required />
              <mat-error>Informe seu nome.</mat-error>
            </mat-form-field>
            <mat-form-field>
              <mat-label>WhatsApp com DDD</mat-label>
              <input
                matInput
                formControlName="whatsapp"
                type="tel"
                inputmode="tel"
                autocomplete="tel-national"
                placeholder="(11) 99999-8888"
                (input)="mascarar()"
                required
              />
              <mat-error>Informe o WhatsApp com DDD.</mat-error>
            </mat-form-field>
            <mat-form-field>
              <mat-label>E-mail (opcional)</mat-label>
              <input
                matInput
                formControlName="email"
                type="email"
                inputmode="email"
                autocomplete="email"
              />
              <mat-error>Confira o e-mail.</mat-error>
            </mat-form-field>
            <!-- Campo isca: escondido para pessoas; robô que preenche é descartado sem aviso. -->
            <div class="isca" aria-hidden="true">
              <label for="website">Site</label>
              <input id="website" formControlName="website" tabindex="-1" autocomplete="off" />
            </div>
            <button mat-flat-button type="submit" class="enviar" [disabled]="enviando()">
              {{ enviando() ? 'Enviando…' : 'Falar com um especialista' }}
            </button>
            <p class="lgpd">
              Usamos seus dados só para falar com você sobre a Performa. Para corrigir ou apagar, é
              só pedir na conversa.
            </p>
          </form>
        }
      </section>
    </main>
  `,
  styles: `
    :host {
      display: block;
      min-height: 100dvh;
      background: linear-gradient(180deg, var(--brand-claro) 0, var(--bg-alt) 320px);
    }
    .pagina {
      max-width: 460px;
      margin: 0 auto;
      padding: 24px 16px 40px;
    }
    .topo {
      display: flex;
      justify-content: center;
      margin-bottom: 20px;
    }
    .topo img {
      height: auto;
    }
    .cartao {
      box-shadow: 0 8px 24px rgb(27 31 39 / 8%);
    }
    h1 {
      font-size: 1.5rem;
      margin-bottom: 8px;
    }
    .sub {
      margin: 0 0 12px;
      color: var(--ink-2);
    }
    .beneficios {
      margin: 0 0 20px;
      padding: 0;
      list-style: none;
      display: grid;
      gap: 6px;
    }
    .beneficios li {
      display: flex;
      gap: 8px;
      align-items: baseline;
    }
    .beneficios li::before {
      content: '✓';
      color: var(--brand-dark);
      font-weight: 700;
    }
    form {
      display: grid;
      gap: 4px;
    }
    .alerta {
      margin: 0 0 12px;
    }
    .enviar {
      width: 100%;
      min-height: 48px;
      margin-top: 8px;
      font-size: 1rem;
    }
    .lgpd {
      margin: 12px 0 0;
      font-size: 0.8125rem;
      color: var(--ink-2);
    }
    .isca {
      position: absolute;
      left: -10000px;
      width: 1px;
      height: 1px;
      overflow: hidden;
    }
    .pronto {
      text-align: center;
      padding: 16px 0;
    }
    .marca {
      width: 56px;
      height: 56px;
      margin: 0 auto 12px;
      border-radius: 50%;
      display: grid;
      place-items: center;
      font-size: 28px;
      font-weight: 700;
      color: var(--ok);
      background: var(--ok-bg);
    }
  `,
})
export class Conhecer {
  private readonly api = inject(CapturaApi);
  private readonly utm = utmDoEndereco(window.location.search);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    nome: ['', [Validators.required, Validators.maxLength(200)]],
    whatsapp: ['', [Validators.required, Validators.pattern(/^\D*(\d\D*){10,13}$/)]],
    email: ['', [Validators.email, Validators.maxLength(200)]],
    website: [''],
  });
  protected readonly enviando = signal(false);
  protected readonly erro = signal<string | null>(null);
  /** Primeiro nome de quem enviou, para a mensagem de obrigado. */
  protected readonly enviado = signal<string | null>(null);

  protected mascarar(): void {
    const c = this.form.controls.whatsapp;
    c.setValue(mascaraDeWhatsapp(c.value), { emitEvent: false });
  }

  protected enviar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.enviando.set(true);
    this.erro.set(null);
    this.api
      .enviar({
        nome: v.nome.trim(),
        whatsapp: v.whatsapp,
        email: v.email.trim() || null,
        website: v.website,
        ...this.utm,
      })
      .subscribe({
        next: () => {
          this.enviando.set(false);
          this.enviado.set(v.nome.trim().split(/\s+/)[0]);
        },
        error: (e: unknown) => {
          this.enviando.set(false);
          this.erro.set(mensagem(e));
        },
      });
  }
}

function mensagem(e: unknown): string {
  if (e instanceof HttpErrorResponse) {
    if (e.status === 429) return 'Recebemos muitos envios agora. Tente de novo em alguns minutos.';
    if (e.status === 400 && typeof e.error?.detail === 'string') return e.error.detail;
  }
  return 'Não foi possível enviar agora. Confira sua internet e tente de novo.';
}
