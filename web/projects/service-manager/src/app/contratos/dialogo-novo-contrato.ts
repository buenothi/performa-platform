import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Empresa, EmpresasApi, ESTAGIOS, formatarDocumento } from '@performa/shared';
import { catchError, debounceTime, distinctUntilChanged, of, startWith, switchMap } from 'rxjs';

/**
 * "Novo contrato" a partir da lista de Contratos: escolhe a empresa e devolve o id dela.
 * O contrato em si continua começando em /contratos/novo?empresaId=..., como pela ficha.
 */
@Component({
  selector: 'app-dialogo-novo-contrato',
  imports: [ReactiveFormsModule, MatAutocompleteModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Novo contrato</h2>
    <mat-dialog-content>
      <p class="mudo">Para qual empresa? O contrato usa o cadastro e os contatos dela.</p>
      <mat-form-field class="campo">
        <mat-label>Empresa</mat-label>
        <input matInput type="search" [formControl]="busca" [matAutocomplete]="auto" autocomplete="off" cdkFocusInitial />
        <mat-hint>Nome, nome fantasia ou CNPJ/CPF</mat-hint>
        <mat-autocomplete #auto="matAutocomplete" [displayWith]="nomeDa" (optionSelected)="escolhida.set($event.option.value)">
          @for (e of opcoes(); track e.id) {
            <mat-option [value]="e">
              <span class="nome">{{ e.razaoSocial }}</span>
              <span class="detalhe">{{ documento(e.documento) }} · {{ estagios[e.estagio] }}</span>
            </mat-option>
          } @empty {
            @if (busca.value && !carregando()) { <mat-option disabled>Nenhuma empresa encontrada</mat-option> }
          }
        </mat-autocomplete>
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button type="button" mat-dialog-close>Voltar</button>
      <button mat-flat-button type="button" [disabled]="!escolhida()" (click)="continuar()">Continuar</button>
    </mat-dialog-actions>
  `,
  styles: `
    .mudo { color: var(--ink-2); margin: 0 0 12px; }
    .campo { width: 100%; min-width: min(420px, 70vw); }
    .nome { display: block; font-weight: 600; line-height: 1.3; }
    .detalhe { display: block; font-size: .8125rem; color: var(--ink-2); line-height: 1.3; }
  `,
})
export class DialogoNovoContrato {
  private readonly ref = inject(MatDialogRef<DialogoNovoContrato, string>);
  protected readonly busca = new FormControl<string | Empresa>('', { nonNullable: true });
  protected readonly opcoes = signal<Empresa[]>([]);
  protected readonly carregando = signal(false);
  protected readonly escolhida = signal<Empresa | null>(null);
  protected readonly estagios: Record<string, string> = ESTAGIOS;
  protected readonly documento = formatarDocumento;
  protected readonly nomeDa = (e: Empresa | string | null) => (typeof e === 'string' ? e : (e?.razaoSocial ?? ''));

  constructor() {
    const api = inject(EmpresasApi);
    this.busca.valueChanges
      .pipe(
        startWith(''),
        debounceTime(250),
        distinctUntilChanged(),
        switchMap((v) => {
          if (typeof v !== 'string') return of(null);
          this.escolhida.set(null);
          this.carregando.set(true);
          return api.listar({ busca: v.trim() || null }).pipe(catchError(() => of([] as Empresa[])));
        }),
        takeUntilDestroyed(inject(DestroyRef)),
      )
      .subscribe((lista) => {
        if (lista === null) return;
        this.carregando.set(false);
        this.opcoes.set(lista.slice(0, 20));
      });
  }

  protected continuar(): void {
    this.ref.close(this.escolhida()?.id);
  }
}
