import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import {
  AgendaApi,
  ConsultaDeAgenda,
  ERRO_AO_CONECTAR,
  Icone,
  NOME_CURTO_DO_PROVEDOR,
  ProvedorDeAgenda,
  ProvedorNaAgenda,
  Sessao,
  diasDaSemana,
  inicioDaSemana,
  mensagemDeErro,
  somarDias,
  TopoFixo,
} from '@performa/shared';

/**
 * Agenda da pessoa logada: a semana com os compromissos do Google Agenda e do Outlook que ela conectou. Cada pessoa
 * conecta a própria conta (OAuth); o administrador só liga os apps em Configurações > Integrações.
 */
@Component({
  selector: 'app-agenda',
  imports: [TopoFixo, DatePipe, RouterLink, MatButtonModule, Icone],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './agenda.html',
  styleUrl: './agenda.scss',
})
export class Agenda {
  protected readonly sessao = inject(Sessao);
  private readonly api = inject(AgendaApi);
  private readonly router = inject(Router);
  private readonly avisar = inject(MatSnackBar);

  protected readonly nomeCurto = NOME_CURTO_DO_PROVEDOR;
  protected readonly semana = signal(inicioDaSemana(new Date()));
  protected readonly provedores = signal<ProvedorNaAgenda[] | null>(null);
  protected readonly consulta = signal<ConsultaDeAgenda | null>(null);
  protected readonly estado = signal<'carregando' | 'ok' | 'erro'>('carregando');
  protected readonly ocupado = signal<ProvedorDeAgenda | null>(null);

  /** Volta do OAuth: /agenda?provedor=google&conexao=ok|erro&motivo=... (só leitura; a URL é limpa ao fechar o aviso). */
  protected readonly retorno = signal(this.lerRetorno());

  protected readonly conectadas = computed(() => (this.provedores() ?? []).filter((p) => p.conexao));
  protected readonly fimDaSemana = computed(() => somarDias(this.semana(), 6));
  protected readonly ehEstaSemana = computed(() => this.semana().getTime() === inicioDaSemana(new Date()).getTime());
  /** Segunda a sexta sempre; sábado e domingo só quando têm compromisso. */
  protected readonly dias = computed(() =>
    diasDaSemana(this.semana(), this.consulta()?.eventos ?? []).filter((d, i) => i < 5 || d.eventos.length > 0),
  );
  protected readonly total = computed(() => this.consulta()?.eventos.length ?? 0);

  constructor() {
    this.carregarConexoes();
  }

  protected carregarConexoes(): void {
    this.estado.set('carregando');
    this.api.conexoes().subscribe({
      next: (r) => {
        this.provedores.set(r.provedores);
        if (r.provedores.some((p) => p.conexao)) {
          this.carregarEventos();
        } else {
          this.consulta.set(null);
          this.estado.set('ok');
        }
      },
      error: () => this.estado.set('erro'),
    });
  }

  protected carregarEventos(): void {
    this.estado.set('carregando');
    this.api.eventos(this.semana(), somarDias(this.semana(), 7)).subscribe({
      next: (c) => {
        this.consulta.set(c);
        this.estado.set('ok');
      },
      error: () => this.estado.set('erro'),
    });
  }

  protected irPara(semanas: number | null): void {
    this.semana.set(semanas === null ? inicioDaSemana(new Date()) : somarDias(this.semana(), semanas * 7));
    if (this.conectadas().length) this.carregarEventos();
  }

  protected conectar(p: ProvedorNaAgenda): void {
    this.ocupado.set(p.provedor);
    this.api.conectar(p.provedor).subscribe({
      // Vai para o Google ou a Microsoft; a volta chega em /agenda?conexao=...
      next: ({ url }) => window.location.assign(url),
      error: (e) => {
        this.ocupado.set(null);
        this.avisar.open(mensagemDeErro(e, 'Não foi possível começar a conexão. Tente de novo.'), 'Fechar', { duration: 6000 });
      },
    });
  }

  protected desconectar(p: ProvedorNaAgenda): void {
    this.ocupado.set(p.provedor);
    this.api.desconectar(p.provedor).subscribe({
      next: () => {
        this.ocupado.set(null);
        this.avisar.open(`${p.nome} desconectado.`, 'Fechar', { duration: 4000 });
        this.carregarConexoes();
      },
      error: (e) => {
        this.ocupado.set(null);
        this.avisar.open(mensagemDeErro(e, 'Não foi possível desconectar agora.'), 'Fechar', { duration: 6000 });
      },
    });
  }

  /** Ação da pessoa (não da carga da tela): tira ?conexao=... da URL. */
  protected fecharRetorno(): void {
    this.retorno.set(null);
    this.router.navigate(['/agenda'], { replaceUrl: true });
  }

  protected ehHoje(d: Date): boolean {
    return d.toDateString() === new Date().toDateString();
  }

  private lerRetorno(): { ok: boolean; texto: string } | null {
    const q = inject(ActivatedRoute).snapshot.queryParamMap;
    const conexao = q.get('conexao');
    if (!conexao) return null;
    const nome = q.get('provedor') === 'microsoft' ? 'Outlook' : 'Google Agenda';
    if (conexao === 'ok') return { ok: true, texto: `${nome} conectado. Seus compromissos aparecem abaixo.` };
    return { ok: false, texto: `${nome}: ${ERRO_AO_CONECTAR[q.get('motivo') ?? ''] ?? ERRO_AO_CONECTAR['INDISPONIVEL']}` };
  }
}
