import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  OnInit,
  computed,
  inject,
  input,
  signal,
  viewChild,
  TemplateRef,
} from '@angular/core';
import { DatePipe } from '@angular/common';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { Router, RouterLink } from '@angular/router';
import {
  CatalogoDeVariaveis,
  MODELO_INICIAL,
  ModeloDocumento,
  ModelosApi,
  Sessao,
  VariavelDoModelo,
  mensagemDeErro,
  pendenciasDoErro,
  Icone,
} from '@performa/shared';

/**
 * Editor do modelo: HTML com variáveis à esquerda, catálogo e pré-visualização à direita. Salvar guarda o rascunho;
 * publicar congela uma versão nova, que é a que os contratos novos usam.
 */
@Component({
  selector: 'app-editor-modelo',
  imports: [Icone, DatePipe, ReactiveFormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatInputModule, MatDialogModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p class="trilha"><a routerLink="/contratos">Contratos</a> / <a routerLink="/contratos/modelos">Modelos</a> / {{ modelo()?.nome ?? 'Novo modelo' }}</p>

    @if (erro()) {
      <p class="alerta" role="alert">{{ erro() }}</p>
    } @else if (id() && !modelo()) {
      <div class="esqueleto" aria-busy="true" aria-label="Carregando modelo"></div>
    } @else {
      <div class="cabecalho">
        <h1><pf-icone nome="modelos" />{{ modelo()?.nome ?? 'Novo modelo' }}</h1>
        <div class="situacao">
          @if (ultimaVersao(); as v) {
            <span class="badge ok">Versão {{ v.numero }} publicada em {{ v.publicadaEm | date: 'dd/MM/yyyy' }}</span>
          } @else {
            <span class="badge alerta-leve">Ainda não publicado</span>
          }
          @if (modelo()?.temRascunho && ultimaVersao()) { <span class="badge">Há alterações não publicadas</span> }
          @if (alterado()) { <span class="badge">Não salvo</span> }
        </div>
      </div>

      <div class="grade">
        <form class="cartao editor" [formGroup]="form" (ngSubmit)="salvar()">
          <div class="linha">
            <mat-form-field class="nome">
              <mat-label>Nome do modelo</mat-label>
              <input matInput formControlName="nome" maxlength="150" required [readonly]="!podeEditar()" />
            </mat-form-field>
            <mat-form-field class="descricao">
              <mat-label>Para que serve (opcional)</mat-label>
              <input matInput formControlName="descricao" maxlength="500" [readonly]="!podeEditar()" />
            </mat-form-field>
          </div>
          <mat-form-field class="corpo">
            <mat-label>Texto do contrato (HTML com variáveis)</mat-label>
            <textarea #corpo matInput formControlName="corpo" rows="26" spellcheck="false" required
                      [readonly]="!podeEditar()"></textarea>
            <mat-hint>Clique numa variável ao lado para inserir onde está o cursor.</mat-hint>
          </mat-form-field>

          @if (problemas().length) {
            <div class="alerta" role="alert">
              <strong>Corrija antes de publicar:</strong>
              <ul>@for (p of problemas(); track p) { <li>{{ p }}</li> }</ul>
            </div>
          }

          @if (podeEditar()) {
            <div class="acoes">
              <button mat-stroked-button type="button" (click)="preVisualizar()">Pré-visualizar</button>
              <button mat-stroked-button type="submit" [disabled]="salvando()">Salvar rascunho</button>
              @if (modelo()) {
                <button mat-flat-button type="button" (click)="publicar()"
                        [disabled]="salvando() || alterado() || !modelo()!.temRascunho">
                  Publicar versão {{ (ultimaVersao()?.numero ?? 0) + 1 }}
                </button>
              }
            </div>
            @if (modelo() && !alterado() && !modelo()!.temRascunho) {
              <p class="mudo">Nada novo para publicar. Contratos novos usam a versão {{ ultimaVersao()?.numero }}.</p>
            } @else if (alterado() && modelo()) {
              <p class="mudo">Salve o rascunho para poder publicar.</p>
            }
          }
        </form>

        <aside class="cartao lateral" aria-labelledby="t-variaveis">
          <h2 id="t-variaveis">Variáveis</h2>
          <p class="mudo dica">Clique para inserir no texto, onde estiver o cursor.</p>
          <div class="catalogo">
            @if (catalogo(); as c) {
              @for (g of grupos(); track g[0]) {
                <h3>{{ g[0] }}</h3>
                <ul>
                  @for (v of g[1]; track v.nome) {
                    <li><button type="button" class="variavel" (click)="inserir(chave(v.nome))" [disabled]="!podeEditar()">
                      <code>{{ chave(v.nome) }}</code><span>{{ v.descricao }}</span>
                    </button></li>
                  }
                </ul>
              }
              <h3>Itens (dentro de each itens)</h3>
              <ul>
                @for (v of c.camposDoItem; track v.nome) {
                  <li><button type="button" class="variavel" (click)="inserir(chave(v.nome))" [disabled]="!podeEditar()">
                    <code>{{ chave(v.nome) }}</code><span>{{ v.descricao }}</span>
                  </button></li>
                }
              </ul>
              <h3>Formatação e blocos</h3>
              <ul>
                @for (f of c.funcoes; track f.nome) {
                  <li><button type="button" class="variavel" (click)="inserir(f.exemplo)" [disabled]="!podeEditar()">
                    <code>{{ f.exemplo }}</code><span>{{ f.resultado }}</span>
                  </button></li>
                }
              </ul>
            } @else {
              <div class="esqueleto" aria-busy="true"></div>
            }
          </div>
        </aside>
      </div>

      @if (modelo()?.versoes?.length) {
        <section class="cartao versoes" aria-labelledby="t-versoes">
          <h2 id="t-versoes">Versões publicadas</h2>
          <p class="mudo">Contratos guardam a versão com que foram gerados; publicar não altera contrato já enviado.</p>
          <ol reversed>
            @for (v of versoesRecentes(); track v.id) {
              <li>Versão {{ v.numero }}, {{ v.publicadaEm | date: 'dd/MM/yyyy HH:mm' }}
                @if (v.variaveisManuais.length) { <span class="mudo">· campos manuais: {{ v.variaveisManuais.join(', ') }}</span> }
              </li>
            }
          </ol>
        </section>
      }
    }

    <!-- A pré-visualização abre por cima do editor, do tamanho da tela, e só quando pedida. -->
    <ng-template #dialogoPrevia>
      <h2 mat-dialog-title>Pré-visualização</h2>
      <mat-dialog-content class="previa">
        <p class="mudo">Com dados de exemplo. Campos manuais aparecem entre colchetes.</p>
        @if (previa(); as html) { <iframe title="Pré-visualização do contrato" sandbox="" [srcdoc]="html"></iframe> }
      </mat-dialog-content>
      <mat-dialog-actions align="end"><button mat-flat-button mat-dialog-close type="button">Fechar</button></mat-dialog-actions>
    </ng-template>
  `,
  styles: `
    .trilha { margin: 0 0 8px; color: var(--ink-2); font-size: .9rem; }
    .trilha a { color: var(--ink-2); }
    .cabecalho { display: flex; flex-wrap: wrap; gap: 8px 16px; align-items: center; margin-bottom: 16px; }
    .cabecalho h1 { margin: 0; }
    .situacao { display: flex; flex-wrap: wrap; gap: 8px; }
    .grade { display: grid; grid-template-columns: minmax(0, 3fr) minmax(300px, 2fr); gap: 16px; align-items: start; }
    @media (max-width: 1100px) { .grade { grid-template-columns: 1fr; } }
    .editor { display: flex; flex-direction: column; gap: 8px; }
    .linha { display: flex; flex-wrap: wrap; gap: 0 16px; }
    .nome { flex: 1 1 240px; }
    .descricao { flex: 2 1 280px; }
    .corpo textarea { font: 13px/1.5 ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; }
    .acoes { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 8px; }
    .mudo { color: var(--ink-2); margin: 4px 0 0; }
    .alerta ul { margin: 4px 0 0; padding-left: 20px; }
    .lateral { padding: 8px 16px 16px; position: sticky; top: 16px; }
    .lateral h2 { margin: 8px 0 0; }
    .dica { font-size: .8125rem; margin: 2px 0 0; }
    .catalogo { max-height: 70vh; overflow-y: auto; padding-top: 8px; }
    .catalogo h3 { font-size: .8125rem; text-transform: uppercase; letter-spacing: .04em; color: var(--ink-2); margin: 16px 0 4px; }
    .catalogo ul { list-style: none; margin: 0; padding: 0; }
    .variavel { display: flex; flex-direction: column; align-items: flex-start; width: 100%; text-align: left; gap: 2px;
                padding: 6px 8px; border: 0; border-radius: 8px; background: none; cursor: pointer; font: inherit; color: var(--ink); }
    .variavel:hover:not(:disabled) { background: var(--bg-alt); }
    .variavel code { font-size: .8125rem; color: var(--brand-dark); word-break: break-all; }
    .variavel span { font-size: .8125rem; color: var(--ink-2); }
    .previa p { margin-top: 0; }
    .previa iframe { width: 100%; height: 70vh; border: 1px solid var(--line); border-radius: 8px; background: #fff; }
    .versoes { margin-top: 16px; }
    .versoes h2 { margin-top: 0; }
  `,
})
export class EditorModelo implements OnInit {
  /** Vazio em /contratos/modelos/novo. */
  readonly id = input<string>();

  protected readonly sessao = inject(Sessao);
  private readonly api = inject(ModelosApi);
  private readonly aviso = inject(MatSnackBar);
  private readonly router = inject(Router);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly textarea = viewChild<ElementRef<HTMLTextAreaElement>>('corpo');
  private readonly dialogoPrevia = viewChild.required<TemplateRef<unknown>>('dialogoPrevia');
  private readonly dialogo = inject(MatDialog);

  protected readonly modelo = signal<ModeloDocumento | null>(null);
  protected readonly catalogo = signal<CatalogoDeVariaveis | null>(null);
  protected readonly erro = signal<string | null>(null);
  protected readonly salvando = signal(false);
  protected readonly problemas = signal<string[]>([]);
  protected readonly previa = signal<SafeHtml | null>(null);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    nome: ['', [Validators.required, Validators.maxLength(150)]],
    descricao: [''],
    corpo: ['', Validators.required],
  });
  private readonly valor = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });
  private readonly salvo = signal('');
  protected readonly alterado = computed(() => JSON.stringify(this.valor()) !== this.salvo());

  protected readonly podeEditar = computed(() => this.sessao.pode('modelos:editar'));
  protected readonly ultimaVersao = computed(() => this.modelo()?.versoes.at(-1) ?? null);
  protected readonly versoesRecentes = computed(() => [...(this.modelo()?.versoes ?? [])].reverse());
  protected readonly grupos = computed(() => {
    const porGrupo = new Map<string, VariavelDoModelo[]>();
    for (const v of this.catalogo()?.variaveis ?? []) {
      porGrupo.set(v.grupo, [...(porGrupo.get(v.grupo) ?? []), v]);
    }
    return [...porGrupo.entries()];
  });

  ngOnInit(): void {
    this.api.variaveis().subscribe({ next: (c) => this.catalogo.set(c), error: () => undefined });
    const id = this.id();
    if (!id) {
      this.form.setValue({ nome: 'Contrato padrão de prestação de serviços', descricao: '', corpo: MODELO_INICIAL });
      return;
    }
    this.api.buscar(id).subscribe({
      next: (m) => this.carregar(m),
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar o modelo.')),
    });
  }

  protected chave(nome: string): string {
    return '{' + '{' + nome + '}' + '}';
  }

  protected inserir(trecho: string): void {
    const el = this.textarea()?.nativeElement;
    const controle = this.form.controls.corpo;
    if (!el) {
      controle.setValue(controle.value + trecho);
      return;
    }
    el.focus();
    el.setRangeText(trecho, el.selectionStart, el.selectionEnd, 'end');
    controle.setValue(el.value);
  }

  protected preVisualizar(): void {
    this.api.preVisualizar(this.form.controls.corpo.value).subscribe({
      next: (p) => {
        this.problemas.set(p.pendencias);
        this.previa.set(p.html ? this.sanitizer.bypassSecurityTrustHtml(p.html) : null);
        // Com pendências e sem documento, as pendências já aparecem acima do editor.
        if (p.html) this.dialogo.open(this.dialogoPrevia(), { width: '960px', maxWidth: '95vw' });
      },
      error: (e) => this.aviso.open(mensagemDeErro(e, 'Não foi possível pré-visualizar.'), 'Ok'),
    });
  }

  protected salvar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const dados = { nome: v.nome, descricao: v.descricao || null, corpo: v.corpo };
    const m = this.modelo();
    this.salvando.set(true);
    (m ? this.api.salvar(m, dados) : this.api.criar(dados)).subscribe({
      next: (salvo) => {
        this.salvando.set(false);
        this.problemas.set([]);
        this.carregar(salvo);
        this.aviso.open('Rascunho salvo.', 'Ok', { duration: 3000 });
        if (!m) this.router.navigate(['/contratos/modelos', salvo.id], { replaceUrl: true });
      },
      error: (e) => this.falhou(e, 'Não foi possível salvar o modelo.'),
    });
  }

  protected publicar(): void {
    const m = this.modelo();
    if (!m) return;
    this.salvando.set(true);
    this.api.publicar(m).subscribe({
      next: (publicado) => {
        this.salvando.set(false);
        this.problemas.set([]);
        this.carregar(publicado);
        this.aviso.open(`Versão ${publicado.versoes.at(-1)?.numero} publicada. Contratos novos já usam esta versão.`, 'Ok');
      },
      error: (e) => this.falhou(e, 'Não foi possível publicar.'),
    });
  }

  private carregar(m: ModeloDocumento): void {
    this.modelo.set(m);
    this.form.setValue({ nome: m.nome, descricao: m.descricao ?? '', corpo: m.corpo });
    this.salvo.set(JSON.stringify(this.form.getRawValue()));
  }

  private falhou(e: unknown, padrao: string): void {
    this.salvando.set(false);
    const lista = pendenciasDoErro(e);
    if (lista.length) {
      this.problemas.set(lista);
    } else {
      this.aviso.open(mensagemDeErro(e, padrao), 'Ok');
    }
  }
}
