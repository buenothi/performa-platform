import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatMenuModule } from '@angular/material/menu';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTabsModule } from '@angular/material/tabs';
import { MatTooltipModule } from '@angular/material/tooltip';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import {
  AcoesDeContato,
  CICLO_DE_VIDA,
  Contato,
  ContatosApi,
  ESTAGIOS,
  Empresa,
  EmpresasApi,
  Estagio,
  EventoHistorico,
  ListaContatos,
  ORIGENS,
  PAPEIS,
  PORTES,
  SEGMENTOS,
  Sessao,
  formatarCep,
  formatarDocumento,
  mensagemDeErro,
  opcoes,
  pendenciasDoCadastro,
} from '@performa/shared';
import { autorDoEvento, textoDoEvento } from './historico';

const ABAS = ['resumo', 'contatos', 'faturamento', 'contratos', 'historico'] as const;
type Aba = (typeof ABAS)[number];

/** Ficha da empresa: responde "o que falta para este cliente avançar". */
@Component({
  selector: 'app-ficha-empresa',
  imports: [DatePipe, RouterLink, MatButtonModule, MatMenuModule, MatTabsModule, MatTooltipModule, ListaContatos],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './ficha-empresa.html',
  styleUrl: './ficha-empresa.scss',
})
export class FichaEmpresa implements OnInit {
  readonly id = input.required<string>();

  protected readonly sessao = inject(Sessao);
  private readonly api = inject(EmpresasApi);
  private readonly acoesContato = inject(AcoesDeContato);
  private readonly aviso = inject(MatSnackBar);
  private readonly router = inject(Router);
  private readonly rota = inject(ActivatedRoute);

  protected readonly empresa = signal<Empresa | null>(null);
  protected readonly contatos = signal<Contato[]>([]);
  protected readonly historico = signal<EventoHistorico[] | null>(null);
  protected readonly erro = signal<string | null>(null);
  protected readonly mudandoEstagio = signal(false);
  protected readonly aba = signal<number>(0);

  protected readonly ciclo = CICLO_DE_VIDA;
  protected readonly estagios = ESTAGIOS;
  protected readonly todosEstagios = opcoes(ESTAGIOS);
  protected readonly segmentos = SEGMENTOS;
  protected readonly portes = PORTES;
  protected readonly origens = ORIGENS;
  protected readonly papeis = PAPEIS;
  protected readonly doc = formatarDocumento;
  protected readonly cep = formatarCep;
  protected readonly texto = textoDoEvento;
  protected readonly autor = autorDoEvento;

  protected readonly pendencias = computed(() => {
    const e = this.empresa();
    return e ? pendenciasDoCadastro(e, this.contatos()) : [];
  });
  protected readonly faltam = computed(() => this.pendencias().filter((p) => !p.ok).length);
  protected readonly proxima = computed(() => this.pendencias().find((p) => !p.ok) ?? null);
  protected readonly posicaoNoCiclo = computed(() => this.ciclo.indexOf(this.empresa()?.estagio ?? 'LEAD'));
  protected readonly sede = computed(() => this.empresa()?.enderecos.find((e) => e.tipo === 'SEDE') ?? null);
  protected readonly cobranca = computed(() => this.empresa()?.enderecos.find((e) => e.tipo === 'COBRANCA') ?? null);

  private contatosApi!: ContatosApi;

  ngOnInit(): void {
    this.contatosApi = this.api.contatos(this.id());
    const aba = this.rota.snapshot.queryParamMap.get('aba') as Aba | null;
    this.aba.set(Math.max(0, ABAS.indexOf(aba ?? 'resumo')));
    this.api.buscar(this.id()).subscribe({
      next: (e) => this.empresa.set(e),
      error: (e) => this.erro.set(mensagemDeErro(e, 'Não foi possível carregar a empresa.')),
    });
    this.carregarContatos();
    if (ABAS[this.aba()] === 'historico') this.carregarHistorico();
  }

  protected trocarAba(i: number): void {
    this.aba.set(i);
    this.router.navigate([], { queryParams: { aba: i === 0 ? null : ABAS[i] }, replaceUrl: true });
    if (ABAS[i] === 'historico') this.carregarHistorico();
  }

  protected irPara(aba: Aba): void {
    this.trocarAba(ABAS.indexOf(aba));
  }

  protected mudarEstagio(novo: Estagio): void {
    const e = this.empresa();
    if (!e || e.estagio === novo) return;
    this.mudandoEstagio.set(true);
    this.api.mudarEstagio(e.id, e.versao, novo).subscribe({
      next: (atualizada) => {
        this.mudandoEstagio.set(false);
        this.empresa.set(atualizada);
        this.historico.set(null);
        this.aviso.open(`Estágio alterado para ${ESTAGIOS[novo]}.`, 'Ok');
      },
      error: (err) => {
        this.mudandoEstagio.set(false);
        this.aviso.open(mensagemDeErro(err, 'Não foi possível mudar o estágio.'), 'Ok');
      },
    });
  }

  protected novoContato(): void {
    this.acoesContato.editar(this.contatosApi, null).subscribe(() => this.aposMudarContatos());
  }

  protected editarContato(c: Contato): void {
    this.acoesContato.editar(this.contatosApi, c).subscribe(() => this.aposMudarContatos());
  }

  protected removerContato(c: Contato): void {
    this.acoesContato.remover(this.contatosApi, c).subscribe((ok) => ok && this.aposMudarContatos());
  }

  protected papeisDe(c: Contato): string {
    return c.papeis.map((p) => this.papeis[p].toLowerCase()).join(', ') || 'sem papel definido';
  }

  private aposMudarContatos(): void {
    this.historico.set(null);
    this.carregarContatos();
  }

  private carregarContatos(): void {
    this.contatosApi.listar().subscribe({ next: (l) => this.contatos.set(l), error: () => this.contatos.set([]) });
  }

  private carregarHistorico(): void {
    if (this.historico()) return;
    this.api.historico(this.id()).subscribe({
      next: (h) => this.historico.set(h),
      error: () => this.historico.set([]),
    });
  }
}
