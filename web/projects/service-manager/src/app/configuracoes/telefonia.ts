import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { Integracao, IntegracoesApi, Ramal, TelefoniaApi, UsuarioDoTime, UsuariosApi } from '@performa/shared';
import { forkJoin } from 'rxjs';
import { Softphone } from '../telefonia/softphone';
import { DialogoRamal, DialogoRamalDados, ResultadoDialogoRamal } from './dialogo-ramal';
import { CartaoIntegracao } from './integracoes';

interface Linha {
  usuario: UsuarioDoTime;
  ramal: Ramal | null;
}

/**
 * Configurações &gt; Telefonia: a central em nuvem (PABX) que o softphone usa e o ramal de cada pessoa do time. A central
 * é a integração PABX (mesmo cartão das outras integrações); os ramais ficam no módulo Telefonia.
 */
@Component({
  selector: 'app-config-telefonia',
  imports: [CartaoIntegracao, MatButtonModule, MatTableModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p class="mudo">O time liga e atende pelo próprio Service Manager, no telefone do canto da tela. O navegador vira um ramal
      da central em nuvem (WebRTC): a central precisa aceitar ramais por WebSocket seguro (<code>wss://</code>). Rotas,
      filas, URA e bina continuam sendo configuradas na central.</p>
    @if (!cofreDisponivel()) {
      <p class="aviso" role="status">O servidor ainda não tem a chave que cifra os segredos (<code>PERFORMA_CHAVE_SEGREDOS</code>),
        então as senhas dos ramais não podem ser gravadas.</p>
    }
    @switch (estado()) {
      @case ('carregando') { <div class="esqueleto" aria-busy="true" aria-label="Carregando telefonia"></div> }
      @case ('erro') { <p class="alerta" role="alert">Não foi possível carregar a telefonia.</p> }
      @default {
        @if (central(); as c) {
          <app-cartao-integracao [integracao]="c" [cofreDisponivel]="cofreDisponivel()" (salva)="centralSalva($event)" />
        }
        <h2 class="titulo">Ramais do time</h2>
        <div class="cartao tabela">
          <table mat-table [dataSource]="linhas()">
            <caption class="sr">Ramal de cada pessoa do time</caption>
            <ng-container matColumnDef="nome">
              <th mat-header-cell *matHeaderCellDef scope="col">Pessoa</th>
              <td mat-cell *matCellDef="let l">
                <span class="nome">{{ l.usuario.nome }}</span>
                <span class="email">{{ l.usuario.email }}</span>
              </td>
            </ng-container>
            <ng-container matColumnDef="ramal">
              <th mat-header-cell *matHeaderCellDef scope="col">Ramal</th>
              <td mat-cell *matCellDef="let l">
                @if (l.ramal) {
                  <span class="numero">{{ l.ramal.numero }}</span>
                  @if (l.ramal.usuarioSip !== l.ramal.numero) { <span class="email">usuário {{ l.ramal.usuarioSip }}</span> }
                } @else { — }
              </td>
            </ng-container>
            <ng-container matColumnDef="situacao">
              <th mat-header-cell *matHeaderCellDef scope="col">Situação</th>
              <td mat-cell *matCellDef="let l">
                @if (!l.ramal) { <span class="badge">Sem ramal</span> }
                @else if (l.ramal.ativo) { <span class="badge ok">Ativo</span> }
                @else { <span class="badge">Desligado</span> }
              </td>
            </ng-container>
            <ng-container matColumnDef="acoes">
              <th mat-header-cell *matHeaderCellDef scope="col"><span class="sr">Ações</span></th>
              <td mat-cell *matCellDef="let l" class="acoes">
                <button mat-button type="button" (click)="configurar(l)">{{ l.ramal ? 'Editar' : 'Dar ramal' }}</button>
              </td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="colunas"></tr>
            <tr mat-row *matRowDef="let l; columns: colunas"></tr>
          </table>
        </div>
        <p class="nota">Só aparecem pessoas ativas ou com convite pendente. A senha de cada ramal fica cifrada e só vai para o
          navegador da própria pessoa, quando ela entra no Service Manager.</p>
      }
    }
  `,
  styles: `
    :host { display: block; max-width: 880px; }
    .mudo { color: var(--ink-2); margin: 0 0 16px; }
    .aviso { padding: 12px; border-radius: 10px; background: var(--atencao-bg); color: var(--atencao); margin: 0 0 16px; }
    .titulo { font-size: 1.05rem; margin: 24px 0 12px; }
    .tabela { padding: 0; overflow-x: auto; }
    table { width: 100%; }
    .nome, .numero { font-weight: 600; }
    .email { display: block; color: var(--ink-2); font-size: .8125rem; }
    .acoes { text-align: right; }
    .nota { color: var(--ink-2); font-size: .8125rem; margin: 12px 0 0; }
  `,
})
export class ConfigTelefonia {
  private readonly integracoes = inject(IntegracoesApi);
  private readonly usuariosApi = inject(UsuariosApi);
  private readonly api = inject(TelefoniaApi);
  private readonly dialogo = inject(MatDialog);
  private readonly aviso = inject(MatSnackBar);
  private readonly softphone = inject(Softphone);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly central = signal<Integracao | null>(null);
  protected readonly cofreDisponivel = signal(true);
  private readonly usuarios = signal<UsuarioDoTime[]>([]);
  private readonly ramais = signal<Ramal[]>([]);
  protected readonly colunas = ['nome', 'ramal', 'situacao', 'acoes'];

  protected readonly linhas = computed<Linha[]>(() => {
    const porUsuario = new Map(this.ramais().map((r) => [r.usuarioId, r]));
    return this.usuarios()
      .filter((u) => u.situacao !== 'DESATIVADO' || porUsuario.has(u.id))
      .map((u) => ({ usuario: u, ramal: porUsuario.get(u.id) ?? null }));
  });

  constructor() {
    forkJoin({ integracoes: this.integracoes.listar(), usuarios: this.usuariosApi.listar(), ramais: this.api.ramais() }).subscribe({
      next: ({ integracoes, usuarios, ramais }) => {
        this.central.set(integracoes.integracoes.find((i) => i.tipo === 'PABX') ?? null);
        this.cofreDisponivel.set(integracoes.cofreDisponivel && ramais.cofreDisponivel);
        this.usuarios.set(usuarios);
        this.ramais.set(ramais.ramais);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }

  protected centralSalva(i: Integracao): void {
    this.central.set(i);
    // Quem está nesta tela pode ter acabado de ligar a central: o telefone do canto tenta de novo.
    this.softphone.iniciar();
  }

  protected configurar(l: Linha): void {
    this.dialogo
      .open<DialogoRamal, DialogoRamalDados, ResultadoDialogoRamal>(DialogoRamal, {
        data: { usuario: l.usuario, ramal: l.ramal, cofreDisponivel: this.cofreDisponivel() },
        width: '560px',
        maxWidth: '96vw',
      })
      .afterClosed()
      .subscribe((r) => {
        if (!r) return;
        if (r === 'removido') {
          this.ramais.update((lista) => lista.filter((x) => x.usuarioId !== l.usuario.id));
          this.aviso.open(`Ramal de ${l.usuario.nome} retirado.`);
        } else {
          this.ramais.update((lista) => [...lista.filter((x) => x.usuarioId !== r.usuarioId), r]);
          this.aviso.open(`Ramal ${r.numero} salvo para ${l.usuario.nome}.`);
        }
        this.softphone.iniciar();
      });
  }
}
