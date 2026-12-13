import { HttpErrorResponse } from '@angular/common/http';
import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { Discador, LinhaTelefonica, Sessao, TelefoniaApi, mensagemDeErro, numeroParaDiscar } from '@performa/shared';
// O JsSIP (~200 kB) só é baixado por quem tem ramal: import dinâmico em registrar().
import type { RTCSession, UA } from 'jssip';
import type { RTCSessionEvent } from 'jssip/lib/UA';

/**
 * Situação do ramal no navegador. {@code indisponivel}: a central está desligada ou a pessoa não tem ramal (não é
 * erro, só não há telefone). {@code falha}: tinha ramal, mas não conectou ou a central recusou o registro.
 */
export type EstadoDoRamal = 'carregando' | 'indisponivel' | 'conectando' | 'pronto' | 'falha';

export type FaseDaChamada = 'tocando' | 'chamando' | 'em-curso';

export interface Chamada {
  direcao: 'entrada' | 'saida';
  numero: string;
  nome: string | null;
  fase: FaseDaChamada;
  /** Quando foi atendida, para o cronômetro. */
  inicio: number | null;
  mudo: boolean;
  espera: boolean;
}

const SO_AUDIO: MediaStreamConstraints = { audio: true, video: false };

/**
 * Softphone do Service Manager: registra o ramal de quem está logado na central em nuvem (SIP sobre WebSocket
 * seguro, WebRTC, com JsSIP) e cuida de uma chamada por vez. A central decide rotas, filas e bina, como em qualquer
 * ramal; aqui é só o aparelho.
 */
@Injectable({ providedIn: 'root' })
export class Softphone implements Discador {
  private readonly api = inject(TelefoniaApi);
  private readonly sessao = inject(Sessao);

  private ua: UA | null = null;
  private linha: LinhaTelefonica | null = null;
  private sessaoSip: RTCSession | null = null;
  private tentativa = 0;
  private readonly audio = typeof Audio === 'undefined' ? null : new Audio();
  private readonly toque = new Toque();

  readonly estado = signal<EstadoDoRamal>('carregando');
  readonly mensagem = signal<string | null>(null);
  readonly chamada = signal<Chamada | null>(null);
  readonly ramal = signal<string | null>(null);
  /** Prefixo que a central pede para número de fora (ex.: 0), para a dica do discador. */
  readonly prefixo = signal<string | null>(null);
  /** Para o painel abrir sozinho quando chega uma chamada. */
  readonly chamou = signal(0);

  readonly pronto = computed(() => this.estado() === 'pronto');
  readonly ocupado = computed(() => this.chamada() !== null);

  constructor() {
    if (this.audio) this.audio.autoplay = true;
    inject(DestroyRef).onDestroy(() => this.encerrar());
    if (typeof window !== 'undefined') {
      // Fechar a aba com chamada em curso desliga de verdade, em vez de deixar o outro lado falando sozinho.
      window.addEventListener('beforeunload', () => this.encerrar());
    }
  }

  /** Busca a linha e registra o ramal. Chamada de novo (ex.: botão "Tentar de novo") recomeça do zero. */
  iniciar(): void {
    if (!this.sessao.pode('telefonia:usar')) {
      this.estado.set('indisponivel');
      return;
    }
    this.encerrar();
    this.estado.set('carregando');
    this.mensagem.set(null);
    this.api.minhaLinha().subscribe({
      next: (linha) => void this.registrar(linha),
      error: (e: unknown) => {
        const semTelefone = e instanceof HttpErrorResponse && (e.status === 409 || e.status === 403);
        this.estado.set(semTelefone ? 'indisponivel' : 'falha');
        this.mensagem.set(mensagemDeErro(e, 'Não foi possível buscar o seu ramal.'));
      },
    });
  }

  private async registrar(linha: LinhaTelefonica): Promise<void> {
    this.linha = linha;
    this.ramal.set(linha.ramal);
    this.prefixo.set(linha.prefixoExterno);
    this.estado.set('conectando');
    const tentativa = ++this.tentativa;
    let JsSIP: typeof import('jssip');
    try {
      JsSIP = await import('jssip');
    } catch {
      this.estado.set('falha');
      this.mensagem.set('Não foi possível carregar o telefone. Recarregue a página.');
      return;
    }
    if (tentativa !== this.tentativa) return; // iniciar() de novo enquanto carregava
    const { UA, WebSocketInterface } = JsSIP;
    let ua: UA;
    try {
      ua = new UA({
        sockets: [new WebSocketInterface(linha.servidorWss)],
        uri: `sip:${linha.usuarioSip}@${linha.dominioSip}`,
        authorization_user: linha.usuarioSip,
        password: linha.senha,
        display_name: linha.nomeExibicao ?? this.sessao.me()?.nome ?? undefined,
        register: true,
        session_timers: false,
        user_agent: 'Performa Service Manager',
      });
    } catch (e) {
      this.estado.set('falha');
      this.mensagem.set('A configuração da central está inválida. Confira Configurações > Telefonia.');
      return;
    }
    ua.on('registered', () => {
      this.estado.set('pronto');
      this.mensagem.set(null);
    });
    ua.on('unregistered', () => {
      if (this.ua === ua && this.estado() === 'pronto') this.estado.set('conectando');
    });
    ua.on('registrationFailed', (e) => {
      this.estado.set('falha');
      this.mensagem.set(motivoDoRegistro(String(e.cause ?? '')));
    });
    ua.on('disconnected', () => {
      // O JsSIP tenta reconectar sozinho; até lá o ramal não recebe chamadas.
      if (this.ua === ua && this.estado() === 'pronto') {
        this.estado.set('conectando');
        this.mensagem.set('Sem conexão com a central. Tentando de novo…');
      }
    });
    ua.on('newRTCSession', (e: RTCSessionEvent) => this.novaSessao(e));
    this.ua = ua;
    ua.start();
  }

  private novaSessao(e: RTCSessionEvent): void {
    if (e.originator !== 'remote') return;
    const s = e.session;
    if (this.sessaoSip) {
      // Uma chamada por vez: a central trata como ocupado (e pode mandar para fila ou correio de voz).
      s.terminate({ status_code: 486, reason_phrase: 'Busy Here' });
      return;
    }
    const quem = s.remote_identity;
    this.acompanhar(s, {
      direcao: 'entrada',
      numero: quem?.uri.user ?? 'Desconhecido',
      nome: quem?.display_name || null,
      fase: 'tocando',
      inicio: null,
      mudo: false,
      espera: false,
    });
    this.toque.tocar();
    this.chamou.update((n) => n + 1);
    avisarNaJanela(quem?.display_name || quem?.uri.user || 'Chamada');
  }

  /** Discador: liga para um ramal ou número de fora. {@code externo} acrescenta o prefixo da central. */
  ligar(numero: string, nome: string | null = null, externo = false): void {
    if (!this.ua || !this.linha || this.estado() !== 'pronto' || this.sessaoSip) return;
    const destino = numeroParaDiscar(numero, this.linha.prefixoExterno, externo);
    if (!destino) return;
    const s = this.ua.call(`sip:${destino}@${this.linha.dominioSip}`, {
      mediaConstraints: SO_AUDIO,
      pcConfig: this.pcConfig(),
    });
    this.acompanhar(s, { direcao: 'saida', numero: destino, nome, fase: 'chamando', inicio: null, mudo: false, espera: false });
    this.chamou.update((n) => n + 1);
  }

  atender(): void {
    const s = this.sessaoSip;
    if (!s || this.chamada()?.fase !== 'tocando') return;
    this.toque.parar();
    s.answer({ mediaConstraints: SO_AUDIO, pcConfig: this.pcConfig() });
  }

  /** Recusa (se está tocando) ou desliga. */
  desligar(): void {
    this.toque.parar();
    try {
      this.sessaoSip?.terminate();
    } catch {
      // Já terminada do outro lado.
    }
  }

  alternarMudo(): void {
    const s = this.sessaoSip;
    if (!s || this.chamada()?.fase !== 'em-curso') return;
    if (s.isMuted().audio) s.unmute({ audio: true });
    else s.mute({ audio: true });
  }

  alternarEspera(): void {
    const s = this.sessaoSip;
    if (!s || this.chamada()?.fase !== 'em-curso') return;
    if (s.isOnHold().local) s.unhold();
    else s.hold();
  }

  /** Tom durante a chamada (URA do outro lado). */
  tecla(tom: string): void {
    if (this.sessaoSip && this.chamada()?.fase === 'em-curso') this.sessaoSip.sendDTMF(tom);
  }

  private acompanhar(s: RTCSession, inicial: Chamada): void {
    this.sessaoSip = s;
    this.chamada.set(inicial);
    const ouvir = (pc: RTCPeerConnection) =>
      pc.addEventListener('track', (ev) => {
        if (this.audio && ev.streams[0]) this.audio.srcObject = ev.streams[0];
      });
    if (s.connection) ouvir(s.connection as unknown as RTCPeerConnection);
    s.on('peerconnection', (e) => ouvir(e.peerconnection as unknown as RTCPeerConnection));
    s.on('progress', () => this.mudar({ fase: inicial.direcao === 'saida' ? 'chamando' : 'tocando' }));
    s.on('confirmed', () => {
      this.toque.parar();
      this.mudar({ fase: 'em-curso', inicio: Date.now() });
    });
    s.on('muted', () => this.mudar({ mudo: true }));
    s.on('unmuted', () => this.mudar({ mudo: false }));
    s.on('hold', (e) => e.originator === 'local' && this.mudar({ espera: true }));
    s.on('unhold', (e) => e.originator === 'local' && this.mudar({ espera: false }));
    const fim = (motivo: string | null) => {
      if (this.sessaoSip !== s) return;
      this.toque.parar();
      this.sessaoSip = null;
      this.chamada.set(null);
      if (this.audio) this.audio.srcObject = null;
      this.mensagem.set(motivo);
    };
    s.on('ended', () => fim(null));
    s.on('failed', (e) => fim(motivoDaFalha(String(e.cause ?? ''), inicial.direcao)));
  }

  private mudar(parte: Partial<Chamada>): void {
    this.chamada.update((c) => (c ? { ...c, ...parte } : c));
  }

  private pcConfig(): RTCConfiguration {
    const ice = (this.linha?.servidoresIce ?? []).map((s) =>
      s.username ? { urls: s.urls, username: s.username, credential: s.credential ?? undefined } : { urls: s.urls },
    );
    return { iceServers: ice };
  }

  /** Desliga a chamada e tira o registro. */
  encerrar(): void {
    this.desligar();
    this.sessaoSip = null;
    this.chamada.set(null);
    const ua = this.ua;
    this.ua = null;
    try {
      ua?.stop();
    } catch {
      // nada a fazer
    }
  }
}

function motivoDoRegistro(causa: string): string {
  if (/auth|reject|forbidden/i.test(causa)) return 'A central recusou o ramal: confira o usuário e a senha em Configurações > Telefonia.';
  if (/connection|transport|request timeout/i.test(causa)) {
    return 'Não foi possível falar com a central. Confira o endereço WSS e se ela aceita WebRTC.';
  }
  return `A central não aceitou o registro (${causa || 'sem motivo'}).`;
}

function motivoDaFalha(causa: string, direcao: 'entrada' | 'saida'): string | null {
  switch (causa) {
    case 'Canceled':
    case 'Terminated':
      return null;
    case 'Busy':
      return 'Ocupado.';
    case 'Rejected':
      return direcao === 'entrada' ? null : 'Chamada recusada.';
    case 'Unavailable':
    case 'Not Found':
    case 'Address Incomplete':
      return 'Número indisponível ou incompleto.';
    case 'No Answer':
    case 'Expires':
      return 'Ninguém atendeu.';
    case 'User Denied Media Access':
      return 'O navegador não liberou o microfone. Permita o microfone para este site e tente de novo.';
    case 'Connection Error':
    case 'Request Timeout':
      return 'A chamada caiu: sem conexão com a central.';
    default:
      return causa ? `A chamada não completou (${causa}).` : null;
  }
}

/** Notificação do sistema quando a aba está escondida e a pessoa já deu permissão. */
function avisarNaJanela(quem: string): void {
  if (typeof document === 'undefined' || !document.hidden || typeof Notification === 'undefined') return;
  if (Notification.permission === 'granted') {
    new Notification('Chamada recebida', { body: quem, tag: 'performa-chamada' });
  }
}

/** Toque de chamada gerado na hora (sem arquivo de áudio): dois bipes a cada 3 s. */
class Toque {
  private ctx: AudioContext | null = null;
  private timer: ReturnType<typeof setInterval> | null = null;

  tocar(): void {
    if (this.timer || typeof AudioContext === 'undefined') return;
    try {
      this.ctx ??= new AudioContext();
      void this.ctx.resume();
    } catch {
      return;
    }
    const bipe = () => {
      const ctx = this.ctx!;
      [0, 0.45].forEach((atraso) => {
        const osc = ctx.createOscillator();
        const vol = ctx.createGain();
        osc.frequency.value = 440;
        vol.gain.value = 0.08;
        osc.connect(vol).connect(ctx.destination);
        const t = ctx.currentTime + atraso;
        osc.start(t);
        osc.stop(t + 0.35);
      });
    };
    bipe();
    this.timer = setInterval(bipe, 3000);
  }

  parar(): void {
    if (this.timer) clearInterval(this.timer);
    this.timer = null;
  }
}
