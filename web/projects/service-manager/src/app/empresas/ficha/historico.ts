import { ESTAGIOS, Estagio, EventoHistorico, PAPEIS, PapelContato } from '@performa/shared';

const CAMPOS: Record<string, string> = {
  razaoSocial: 'razão social',
  nomeFantasia: 'nome fantasia',
  inscricaoEstadual: 'inscrição estadual',
  inscricaoMunicipal: 'inscrição municipal',
  segmento: 'segmento',
  porte: 'porte',
  qtdUsuarios: 'quantidade de usuários',
  origem: 'origem',
  enderecos: 'endereços',
};

function papeis(d: Record<string, unknown>): string {
  const lista = (d['papeis'] as PapelContato[] | undefined) ?? [];
  return lista.length ? ` (${lista.map((p) => PAPEIS[p]?.toLowerCase() ?? p).join(', ')})` : '';
}

/** Frase do histórico em português, sem dado pessoal (a auditoria não guarda). */
export function textoDoEvento(e: EventoHistorico): string {
  const d = e.detalhes ?? {};
  switch (e.acao) {
    case 'EMPRESA_CRIADA':
      return 'Empresa cadastrada';
    case 'EMPRESA_ATUALIZADA': {
      const campos = ((d['campos'] as string[] | undefined) ?? []).map((c) => CAMPOS[c] ?? c);
      return campos.length ? `Cadastro atualizado: ${campos.join(', ')}` : 'Cadastro atualizado';
    }
    case 'ESTAGIO_ALTERADO':
      return `Estágio mudou de ${ESTAGIOS[d['de'] as Estagio] ?? d['de']} para ${ESTAGIOS[d['para'] as Estagio] ?? d['para']}`;
    case 'CONTATO_CRIADO':
      return `Contato cadastrado${papeis(d)}`;
    case 'CONTATO_ATUALIZADO':
      return `Contato atualizado${papeis(d)}`;
    case 'CONTATO_REMOVIDO':
      return 'Contato removido (dados pessoais apagados)';
    default:
      return e.acao;
  }
}

export function autorDoEvento(e: EventoHistorico, eu: string | undefined): string {
  if (eu && e.atorId === eu) return 'por você';
  return e.atorTipo === 'CLIENTE' ? 'pelo cliente' : 'pelo time Performa';
}
