import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatDividerModule } from '@angular/material/divider';
import { MatMenuModule } from '@angular/material/menu';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTabsModule } from '@angular/material/tabs';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import {
  AcoesDeContato,
  CICLO_DE_VIDA,
  Contato,
  ContatosApi,
  ContratoResumo,
  ContratosApi,
  ESTAGIOS,
  Empresa,
  EmpresasApi,
  Estagio,
  EventoHistorico,
  Icone,
  ListaContatos,
  ORIGENS,
  PAPEIS,
  PORTES,
  SEGMENTOS,
  STATUS_CONTRATO,
  PedirMotivo,
  Sessao,
  NomesDoTime,
  classeDoStatus,
  formatarCep,
  formatarDocumento,
  formatarMoeda,
  mensagemDeErro,
  pendenciasDoCadastro,
  Trilha,
  TopoFixo,
} from '@performa/shared';
import { autorDoEvento, textoDoEvento } from './historico';
import { LembretesDaEmpresa } from './lembretes';

const ABAS = ['resumo', 'contatos', 'faturamento', 'contratos', 'lembretes', 'historico'] as const;
type Aba = (typeof ABAS)[number];

/** Ficha da empresa: responde "o que falta para este cliente avançar". */
@Component({
  selector: 'app-ficha-empresa',
  imports: [TopoFixo, DatePipe, RouterLink, MatButtonModule, MatDividerModule, MatMenuModule, MatTabsModule, ListaContatos, Icone, Trilha,
    LembretesDaEmpresa],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './ficha-empresa.html',
  styleUrl: './ficha-empresa.scss',
})
export class FichaEmpresa implements OnInit {
  readonly id = input.required<string>();

  protected readonly sessao = inject(Sessao);
  private readonly api = inject(EmpresasApi);
  private readonly contratosApi = inject(ContratosApi);
  private readonly acoesContato = inject(AcoesDeContato);
  private readonly aviso = inject(MatSnackBar);
  private readonly pedirMotivo = inject(PedirMotivo);
  private readonly router = inject(Router);
  private readonly rota = inject(ActivatedRoute);

  protected readonly empresa = signal<Empresa | null>(null);
  protected readonly contatos = signal<Contato[]>([]);
  protected readonly historico = signal<EventoHistorico[] | null>(null);
  protected readonly contratos = signal<ContratoResumo[] | null>(null);
  protected readonly erroContratos = signal<string | null>(null);
  protected readonly erro = signal<string | null>(null);
  protected readonly mudandoEstagio = signal(false);
  protected readonly aba = signal<number>(0);

  protected readonly ciclo = CICLO_DE_VIDA;
  protected readonly estagios = ESTAGIOS;
  /** Saídas do ciclo normal: pedem confirmação com motivo, que vai para o histórico. */
  protected readonly foraDoCiclo: [Estagio, string][] = [['SUSPENSO', 'Suspender'], ['ENCERRADO', 'Encerrar']];
  protected readonly segmentos = SEGMENTOS;
  protected readonly portes = PORTES;
  protected readonly origens = ORIGENS;
  protected readonly papeis = PAPEIS;
  protected readonly doc = formatarDocumento;
  protected readonly cep = formatarCep;
  protected readonly time = inject(NomesDoTime);
  protected readonly texto = (ev: EventoHistorico) => textoDoEvento(ev, (id) => this.time.nome(id));
  protected readonly mudandoResponsavel = signal(false);
  protected readonly autor = autorDoEvento;
  protected readonly statusContrato = STATUS_CONTRATO;
  protected readonly classeContrato = classeDoStatus;
  protected readonly moeda = formatarMoeda;

  protected readonly pendencias = computed(() => {
    const e = this.empresa();
    return e ? pendenciasDoCadastro(e, this.contatos()) : [];
  });
  protected readonly faltam = computed(() => this.pendencias().filter((p) => !p.ok).length);
  protected readonly proxima = computed(() => this.pendencias().find((p) => !p.ok) ?? null);
  /** Etapa seguinte do ciclo, sugerida em destaque no menu. Nada quando já está em Ativo ou fora do ciclo. */
  protected readonly proximoEstagio = computed<Estagio | null>(() => {
    const i = this.ciclo.indexOf(this.empresa()?.estagio ?? 'LEAD');
    return i >= 0 && i < this.ciclo.length - 1 ? this.ciclo[i + 1] : null;
  });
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
    this.aoAbrir(ABAS[this.aba()]);
  }

  protected trocarAba(i: number): void {
    this.aba.set(i);
    this.router.navigate([], { queryParams: { aba: i === 0 ? null : ABAS[i] }, replaceUrl: true });
    this.aoAbrir(ABAS[i]);
  }

  private aoAbrir(aba: Aba): void {
    if (aba === 'historico') this.carregarHistorico();
    if (aba === 'contratos' && this.contratos() === null) {
      this.contratosApi.daEmpresa(this.id()).subscribe({
        next: (l) => this.contratos.set(l),
        error: (e) => this.erroContratos.set(mensagemDeErro(e, 'Não foi possível carregar os contratos.')),
      });
    }
  }

  protected irPara(aba: Aba): void {
    this.trocarAba(ABAS.indexOf(aba));
  }

  protected mudarEstagio(novo: Estagio): void {
    const e = this.empresa();
    if (!e || e.estagio === novo) return;
    if (novo === 'SUSPENSO' || novo === 'ENCERRADO') {
      const suspender = novo === 'SUSPENSO';
      this.pedirMotivo
        .abrir({
          titulo: suspender ? 'Suspender a empresa?' : 'Encerrar a empresa?',
          texto: suspender
            ? `${e.razaoSocial} sai do ciclo até ser retomada. O motivo fica no histórico.`
            : `${e.razaoSocial} deixa de ser cliente. O motivo fica no histórico.`,
          rotulo: suspender ? 'Motivo da suspensão' : 'Motivo do encerramento',
          confirmar: suspender ? 'Suspender' : 'Encerrar',
        })
        .subscribe((motivo) => this.enviarEstagio(e, novo, motivo));
      return;
    }
    this.enviarEstagio(e, novo);
  }

  protected definirResponsavel(responsavelId: string | null): void {
    const e = this.empresa();
    if (!e || (e.responsavelId ?? null) === responsavelId) return;
    this.mudandoResponsavel.set(true);
    this.api.definirResponsavel(e.id, e.versao, responsavelId).subscribe({
      next: (atualizada) => {
        this.mudandoResponsavel.set(false);
        this.empresa.set(atualizada);
        this.historico.set(null);
        this.aviso.open(responsavelId ? `Responsável: ${this.time.nome(responsavelId)}.` : 'Empresa sem responsável.', 'Ok');
      },
      error: (err) => {
        this.mudandoResponsavel.set(false);
        this.aviso.open(mensagemDeErro(err, 'Não foi possível trocar o responsável.'), 'Ok');
      },
    });
  }

  private enviarEstagio(e: Empresa, novo: Estagio, motivo?: string): void {
    this.mudandoEstagio.set(true);
    this.api.mudarEstagio(e.id, e.versao, novo, motivo).subscribe({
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
