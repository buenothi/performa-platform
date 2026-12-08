import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatMenuModule } from '@angular/material/menu';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import {
  PapelDoTime,
  ROTULO_PAPEL_TIME,
  SITUACAO_USUARIO,
  Sessao,
  UsuarioComConvite,
  UsuarioDoTime,
  UsuariosApi,
  mensagemDeErro,
} from '@performa/shared';
import { firstValueFrom } from 'rxjs';
import { DialogoConvite } from './dialogo-convite';
import { DialogoUsuario, DialogoUsuarioDados } from './dialogo-usuario';

/** Confirmação antes de desativar: a pessoa perde o acesso na hora. */
@Component({
  selector: 'app-confirma-desativar',
  imports: [MatButtonModule, MatDialogModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Desativar {{ nome }}?</h2>
    <mat-dialog-content>A pessoa sai do Service Manager na hora e não consegue entrar de novo até alguém reativar.
      O histórico do que ela fez continua guardado.</mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" [mat-dialog-close]="false">Cancelar</button>
      <button mat-flat-button type="button" [mat-dialog-close]="true">Desativar</button>
    </mat-dialog-actions>
  `,
})
export class ConfirmaDesativar {
  protected readonly nome = inject<string>(MAT_DIALOG_DATA);
}

/** Configurações > Usuários: quem do time Performa entra no Service Manager e com quais papéis. */
@Component({
  selector: 'app-usuarios',
  imports: [DatePipe, MatButtonModule, MatMenuModule, MatTableModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="topo">
      <p class="mudo">Pessoas do time Performa com acesso ao Service Manager. Clientes entram pelo Smart Cloud e não aparecem aqui.</p>
      <button mat-flat-button type="button" (click)="novo()" [disabled]="papeis().length === 0">Novo usuário</button>
    </div>

    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando usuários"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar os usuários.</p> }
      @default {
        <div class="cartao tabela">
          <table mat-table [dataSource]="usuarios()">
            <caption class="sr">Usuários do time</caption>
            <ng-container matColumnDef="nome">
              <th mat-header-cell *matHeaderCellDef scope="col">Nome</th>
              <td mat-cell *matCellDef="let u">
                <span class="nome">{{ u.nome }}</span>@if (u.id === eu()) { <span class="voce">(você)</span> }
                <span class="email">{{ u.email }}</span>
              </td>
            </ng-container>
            <ng-container matColumnDef="papeis">
              <th mat-header-cell *matHeaderCellDef scope="col">Papéis</th>
              <td mat-cell *matCellDef="let u">{{ rotulos(u.papeis) }}</td>
            </ng-container>
            <ng-container matColumnDef="situacao">
              <th mat-header-cell *matHeaderCellDef scope="col">Situação</th>
              <td mat-cell *matCellDef="let u">
                <span [class]="'badge ' + classe(u)">{{ situacao[u.situacao] }}</span>
                @if (u.situacao === 'CONVITE_PENDENTE' && u.conviteExpiraEm) {
                  <span class="detalhe">link até {{ u.conviteExpiraEm | date: 'dd/MM HH:mm' }}</span>
                } @else if (u.situacao === 'CONVITE_PENDENTE') {
                  <span class="detalhe">link expirado</span>
                }
              </td>
            </ng-container>
            <ng-container matColumnDef="acesso">
              <th mat-header-cell *matHeaderCellDef scope="col">Último acesso</th>
              <td mat-cell *matCellDef="let u">{{ u.ultimoAcessoEm ? (u.ultimoAcessoEm | date: 'dd/MM/yyyy HH:mm') : '—' }}</td>
            </ng-container>
            <ng-container matColumnDef="acoes">
              <th mat-header-cell *matHeaderCellDef scope="col"><span class="sr">Ações</span></th>
              <td mat-cell *matCellDef="let u" class="acoes">
                <button mat-icon-button type="button" [matMenuTriggerFor]="menu" [attr.aria-label]="'Ações de ' + u.nome">
                  <svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true"><path fill="currentColor" d="M12 8a2 2 0 1 0 0-4 2 2 0 0 0 0 4zm0 2a2 2 0 1 0 0 4 2 2 0 0 0 0-4zm0 6a2 2 0 1 0 0 4 2 2 0 0 0 0-4z"/></svg>
                </button>
                <mat-menu #menu="matMenu" xPosition="before">
                  <button mat-menu-item type="button" (click)="editar(u)">Editar nome e papéis</button>
                  @if (u.situacao !== 'DESATIVADO') {
                    <button mat-menu-item type="button" (click)="gerarLink(u)">
                      {{ u.situacao === 'CONVITE_PENDENTE' ? 'Gerar novo link de convite' : 'Gerar link para nova senha' }}
                    </button>
                    @if (u.id !== eu()) {
                      <button mat-menu-item type="button" (click)="desativar(u)">Desativar</button>
                    }
                  } @else {
                    <button mat-menu-item type="button" (click)="reativar(u)">Reativar</button>
                  }
                </mat-menu>
              </td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="colunas"></tr>
            <tr mat-row *matRowDef="let u; columns: colunas" [class.inativo]="u.situacao === 'DESATIVADO'"></tr>
          </table>
        </div>
        <p class="nota">Papéis novos valem no próximo login da pessoa. Por enquanto a entrada é com e-mail e senha; a
          verificação em duas etapas (MFA) entra numa próxima etapa.</p>
      }
    }
  `,
  styles: `
    .topo { display: flex; gap: 16px; align-items: flex-start; justify-content: space-between; flex-wrap: wrap; margin-bottom: 16px; }
    .mudo { color: var(--ink-2); margin: 0; flex: 1 1 320px; }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; }
    .nome { font-weight: 600; }
    .voce { color: var(--ink-2); margin-left: 4px; }
    .email { display: block; color: var(--ink-2); font-size: .8125rem; }
    .detalhe { display: block; color: var(--ink-2); font-size: .75rem; margin-top: 2px; }
    .acoes { width: 48px; text-align: right; }
    tr.inativo td { color: var(--ink-2); }
    .nota { color: var(--ink-2); font-size: .8125rem; margin: 12px 0 0; }
  `,
})
export class Usuarios {
  private readonly api = inject(UsuariosApi);
  private readonly dialogo = inject(MatDialog);
  private readonly aviso = inject(MatSnackBar);
  private readonly sessao = inject(Sessao);
  protected readonly usuarios = signal<UsuarioDoTime[]>([]);
  protected readonly papeis = signal<PapelDoTime[]>([]);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly situacao: Record<string, string> = SITUACAO_USUARIO;
  protected readonly colunas = ['nome', 'papeis', 'situacao', 'acesso', 'acoes'];
  protected readonly eu = () => this.sessao.me()?.usuarioId;

  constructor() {
    this.carregar();
    this.api.papeis().subscribe({ next: (p) => this.papeis.set(p) });
  }

  protected rotulos(papeis: string[]): string {
    return papeis.map((p) => ROTULO_PAPEL_TIME[p] ?? p).join(', ');
  }

  protected classe(u: UsuarioDoTime): string {
    return u.situacao === 'ATIVO' ? 'ok' : u.situacao === 'CONVITE_PENDENTE' ? 'alerta-leve' : '';
  }

  protected novo(): void {
    this.abrir(null, (d) => this.api.criar(d)).then((r) => {
      if (r) {
        this.carregar();
        this.mostrarConvite(r as UsuarioComConvite);
      }
    });
  }

  protected editar(u: UsuarioDoTime): void {
    this.abrir(u, (d) => this.api.atualizar(u.id, { nome: d.nome, papeis: d.papeis })).then((r) => {
      if (r) {
        this.carregar();
        this.aviso.open('Usuário atualizado.');
      }
    });
  }

  protected gerarLink(u: UsuarioDoTime): void {
    this.api.gerarConvite(u.id).subscribe({
      next: (r) => {
        this.carregar();
        this.mostrarConvite(r);
      },
      error: (e) => this.aviso.open(mensagemDeErro(e, 'Não foi possível gerar o link.')),
    });
  }

  protected async desativar(u: UsuarioDoTime): Promise<void> {
    const ok = await firstValueFrom(this.dialogo.open(ConfirmaDesativar, { data: u.nome }).afterClosed());
    if (!ok) return;
    this.api.desativar(u.id).subscribe({
      next: () => {
        this.carregar();
        this.aviso.open(`${u.nome} foi desativado.`);
      },
      error: (e) => this.aviso.open(mensagemDeErro(e, 'Não foi possível desativar.')),
    });
  }

  protected reativar(u: UsuarioDoTime): void {
    this.api.reativar(u.id).subscribe({
      next: () => {
        this.carregar();
        this.aviso.open(`${u.nome} foi reativado.`);
      },
      error: (e) => this.aviso.open(mensagemDeErro(e, 'Não foi possível reativar.')),
    });
  }

  private abrir(usuario: UsuarioDoTime | null, gravar: DialogoUsuarioDados['gravar']): Promise<unknown> {
    const data: DialogoUsuarioDados = { usuario, papeis: this.papeis(), gravar };
    return firstValueFrom(this.dialogo.open(DialogoUsuario, { data, width: '560px', maxWidth: '95vw' }).afterClosed());
  }

  private mostrarConvite(r: UsuarioComConvite): void {
    this.dialogo.open(DialogoConvite, { data: r, width: '560px', maxWidth: '95vw' });
  }

  private carregar(): void {
    this.api.listar().subscribe({
      next: (l) => {
        this.usuarios.set(l);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }
}
