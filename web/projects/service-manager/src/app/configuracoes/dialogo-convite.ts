import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { UsuarioComConvite } from '@performa/shared';

/**
 * Mostra o link de convite para o administrador copiar e mandar à pessoa (WhatsApp, e-mail). O link só aparece
 * aqui: o servidor guarda apenas o hash dele.
 */
@Component({
  selector: 'app-dialogo-convite',
  imports: [DatePipe, MatButtonModule, MatDialogModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Link de acesso de {{ dados.usuario.nome }}</h2>
    <mat-dialog-content>
      <p>Mande este link para <strong>{{ dados.usuario.email }}</strong>. Por ele a pessoa cria a própria senha e depois
        entra no Service Manager com o e-mail.</p>
      <div class="link">
        <code id="link-convite">{{ dados.convite.url }}</code>
        <button mat-flat-button type="button" (click)="copiar()" aria-describedby="link-convite">
          {{ copiado() ? 'Copiado' : 'Copiar link' }}
        </button>
      </div>
      <p class="nota">Vale até {{ dados.convite.expiraEm | date: "dd/MM/yyyy 'às' HH:mm" }} e funciona uma vez só.
        Ele não aparece de novo: se perder, gere outro na lista de usuários.</p>
      <p class="sr" role="status">{{ copiado() ? 'Link copiado' : '' }}</p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" mat-dialog-close>Fechar</button>
    </mat-dialog-actions>
  `,
  styles: `
    .link { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; background: var(--bg-alt);
      border: 1px solid var(--line); border-radius: 10px; padding: 8px 8px 8px 12px; }
    code { flex: 1 1 240px; word-break: break-all; font-size: .8125rem; }
    .nota { color: var(--ink-2); margin-bottom: 0; }
  `,
})
export class DialogoConvite {
  protected readonly dados = inject<UsuarioComConvite>(MAT_DIALOG_DATA);
  protected readonly copiado = signal(false);

  protected async copiar(): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.dados.convite.url);
      this.copiado.set(true);
    } catch {
      // Sem permissão de área de transferência: seleciona o texto para o Ctrl+C.
      const el = document.getElementById('link-convite');
      if (el) window.getSelection()?.selectAllChildren(el);
    }
  }
}
