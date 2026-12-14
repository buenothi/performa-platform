import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CICLO_DE_VIDA, Estagio } from './modelo';

export type ComQuem = 'CLIENTE' | 'TIME';
export type ProximoPasso =
  | 'ACEITE_DO_CONTRATO'
  | 'INICIO_DA_VIGENCIA'
  | 'COMPLETAR_CADASTRO'
  | 'ENVIAR_CONTRATO'
  | 'CRIAR_CONTRATO'
  | 'AVANCAR_ESTAGIO';
export type IdDePendencia = 'sede' | 'usuarios' | 'focal' | 'signatario';

/** Contrato que está andando na empresa: o que espera aceite ou, se não houver, o assinado à espera da vigência. */
export interface ContratoNoPainel {
  id: string;
  numero: string;
  status: 'AGUARDANDO_ASSINATURA' | 'ASSINADO';
  desde: string;
  diasNoStatus: number;
  vigenciaInicio: string | null;
}

export interface EmpresaNoPainel {
  id: string;
  razaoSocial: string;
  nomeFantasia: string | null;
  estagio: Estagio;
  responsavelId: string | null;
  atualizadoEm: string;
  diasParada: number;
  pendencias: IdDePendencia[];
  comQuem: ComQuem;
  proximoPasso: ProximoPasso;
  contrato: ContratoNoPainel | null;
}

/** Prazos que fazem algo aparecer como atrasado (vêm da Core API). */
export interface LimitesDoPainel {
  diasParada: number;
  diasSemAceite: number;
}

export interface Painel {
  geradoEm: string;
  limites: LimitesDoPainel;
  porEstagio: Partial<Record<Estagio, number>>;
  porResponsavel: Partial<Record<ComQuem, number>>;
  empresas: EmpresaNoPainel[];
}

/** Aba Números do painel (GET /api/v1/painel/numeros). */
export interface NumerosDoPainel {
  geradoEm: string;
  dias: number;
  limites: LimitesDoPainel;
  porEstagio: Partial<Record<Estagio, number>>;
  /** Dias médios em cada estágio, das passagens que terminaram no período. */
  tempoMedioPorEstagio: Partial<Record<Estagio, number>>;
  /** Entradas em cada estágio no período (LEAD = empresas novas). */
  entradasPorEstagio: Partial<Record<Estagio, number>>;
  cicloMedioDias: number | null;
  ciclosConcluidos: number;
  pendencias: Partial<Record<IdDePendencia, number>>;
  noCiclo: number;
  semResponsavel: number;
  paradas: number;
  contratos: { aguardandoAceite: number; semAceiteHaMaisDe: number; aguardandoVigencia: number; ativos: number };
  /** Só com a permissão painel:financeiro; null para os outros. */
  receita: { mensalContratada: number; mensalNova: number; implantacao: number; mensalAAtivar: number } | null;
}

export const PERIODOS_DO_PAINEL = [7, 30, 90, 365] as const;
export type PeriodoDoPainel = (typeof PERIODOS_DO_PAINEL)[number];

export const COM_QUEM: Record<ComQuem, string> = { CLIENTE: 'Com o cliente', TIME: 'Com o time' };

export const PROXIMOS_PASSOS: Record<ProximoPasso, string> = {
  ACEITE_DO_CONTRATO: 'Aceitar o contrato',
  INICIO_DA_VIGENCIA: 'Começar a vigência',
  COMPLETAR_CADASTRO: 'Completar o cadastro',
  ENVIAR_CONTRATO: 'Revisar e enviar o contrato',
  CRIAR_CONTRATO: 'Montar o contrato',
  AVANCAR_ESTAGIO: 'Avançar o estágio',
};

/** Rótulos curtos das pendências (as mesmas de pendenciasDoCadastro), para caber numa célula da tabela. */
export const PENDENCIAS: Record<IdDePendencia, string> = {
  sede: 'Sede',
  usuarios: 'Usuários',
  focal: 'Ponto focal',
  signatario: 'Signatário',
};

/** Filtros da aba Hoje; os contadores do topo usam a mesma regra. */
export type FiltroDoPainel = 'TODAS' | 'SEM_ACEITE' | 'PARADAS' | 'CLIENTE' | 'TIME' | 'SEM_RESPONSAVEL';

export function passaNoFiltro(e: EmpresaNoPainel, f: FiltroDoPainel, limites: LimitesDoPainel): boolean {
  switch (f) {
    case 'TODAS':
      return true;
    case 'SEM_ACEITE':
      return e.contrato?.status === 'AGUARDANDO_ASSINATURA' && e.contrato.diasNoStatus >= limites.diasSemAceite;
    case 'PARADAS':
      return e.diasParada >= limites.diasParada;
    case 'SEM_RESPONSAVEL':
      return !e.responsavelId;
    default:
      return e.comQuem === f;
  }
}

/** Uma linha do funil: quantas empresas estão no estágio e quanto tempo elas costumam ficar nele. */
export interface LinhaDoFunil {
  estagio: Estagio;
  empresas: number;
  /** Largura da barra, de 0 a 100, em relação ao estágio mais cheio. */
  largura: number;
  tempoMedio: number | null;
  /** O estágio que segura as empresas por mais tempo. */
  maisLento: boolean;
}

export function linhasDoFunil(n: NumerosDoPainel): LinhaDoFunil[] {
  const contagens = CICLO_DE_VIDA.map((s) => n.porEstagio[s] ?? 0);
  const maior = Math.max(1, ...contagens);
  // Ativo é o destino do ciclo: o tempo nele não diz onde o onboarding emperra.
  const pior = Math.max(0, ...CICLO_DE_VIDA.filter((s) => s !== 'ATIVO').map((s) => n.tempoMedioPorEstagio[s] ?? 0));
  return CICLO_DE_VIDA.map((s, i) => {
    const tempo = s === 'ATIVO' ? null : (n.tempoMedioPorEstagio[s] ?? null);
    return {
      estagio: s,
      empresas: contagens[i],
      largura: Math.round((contagens[i] / maior) * 100),
      tempoMedio: tempo,
      maisLento: tempo !== null && pior > 0 && tempo === pior,
    };
  });
}

/** Painel inicial do time (Service Manager). */
@Injectable({ providedIn: 'root' })
export class PainelApi {
  private readonly http = inject(HttpClient);

  buscar(): Observable<Painel> {
    return this.http.get<Painel>('/api/v1/painel');
  }

  numeros(dias: PeriodoDoPainel): Observable<NumerosDoPainel> {
    return this.http.get<NumerosDoPainel>('/api/v1/painel/numeros', { params: { dias } });
  }
}
