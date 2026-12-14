import { ChangeDetectionStrategy, Component, inject, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { formatarTelefone } from '../documento';
import { Contato, PAPEIS } from '../modelo';
import { DISCADOR } from '../telefonia';

/** Contatos em cartões: cabe na tela larga do time e no celular do cliente. */
@Component({
  selector: 'pf-lista-contatos',
  imports: [MatButtonModule, MatChipsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (contatos().length === 0) {
      <div class="vazio">
        <p>Nenhum contato ainda. Cadastre quem é o ponto focal e quem assina o contrato.</p>
        @if (podeEditar()) {
          <button mat-flat-button type="button" (click)="novo.emit()">Novo contato</button>
        }
      </div>
    } @else {
      <ul class="cartoes">
        @for (c of contatos(); track c.id) {
          <li class="cartao">
            <h3>{{ c.nome }}</h3>
            @if (c.cargo) {
              <p class="cargo">{{ c.cargo }}</p>
            }
            @if (c.papeis.length) {
              <mat-chip-set [attr.aria-label]="'Papéis de ' + c.nome">
                @for (p of c.papeis; track p) {
                  <mat-chip [disableRipple]="true">{{ rotulos[p] }}</mat-chip>
                }
              </mat-chip-set>
            }
            <dl>
              @if (c.email) {
                <dt>E-mail</dt>
                <dd><a [href]="'mailto:' + c.email">{{ c.email }}</a></dd>
              }
              @if (c.telefone) {
                <dt>Telefone</dt>
                <!-- No Service Manager, com o softphone pronto, o clique liga pela central; senão é um link tel:. -->
                <dd><a [href]="'tel:+55' + c.telefone" (click)="ligar($event, c.telefone, c.nome)">{{ tel(c.telefone) }}</a></dd>
              }
              @if (c.whatsapp) {
                <dt>WhatsApp</dt>
                <dd><a [href]="'https://wa.me/55' + c.whatsapp" target="_blank" rel="noopener">{{ tel(c.whatsapp) }}</a></dd>
              }
            </dl>
            @if (podeEditar()) {
              <div class="acoes">
                <button mat-button type="button" (click)="editar.emit(c)" [attr.aria-label]="'Editar ' + c.nome">Editar</button>
                <button mat-button type="button" class="perigo" (click)="remover.emit(c)" [attr.aria-label]="'Remover ' + c.nome">
                  Remover
                </button>
              </div>
            }
          </li>
        }
      </ul>
    }
  `,
  styles: `
    .cartoes { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 16px; margin: 0; padding: 0; list-style: none; }
    .cartao { display: flex; flex-direction: column; gap: 8px; padding: 16px; }
    h3 { margin: 0; font-size: 1.05rem; }
    .cargo { margin: 0; color: var(--ink-2); }
    dl { display: grid; grid-template-columns: auto 1fr; gap: 2px 12px; margin: 4px 0 0; font-size: .925rem; }
    dt { color: var(--ink-2); }
    dd { margin: 0; overflow-wrap: anywhere; }
    a { color: var(--brand-dark); }
    .acoes { display: flex; gap: 4px; margin-top: auto; padding-top: 4px; }
    .perigo { color: var(--perigo); }
    .vazio { padding: 32px 16px; text-align: center; color: var(--ink-2); background: #fff; border: 1px dashed var(--line); border-radius: var(--radius); }
  `,
})
export class ListaContatos {
  readonly contatos = input.required<Contato[]>();
  readonly podeEditar = input(false);
  readonly novo = output<void>();
  readonly editar = output<Contato>();
  readonly remover = output<Contato>();
  protected readonly rotulos = PAPEIS;
  protected readonly tel = formatarTelefone;
  private readonly discador = inject(DISCADOR, { optional: true });

  protected ligar(evento: Event, numero: string, nome: string): void {
    if (!this.discador?.pronto()) return;
    evento.preventDefault();
    this.discador.ligar(numero, nome, true);
  }
}
