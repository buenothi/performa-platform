import { DadosCadastrais, DadosCnpj, Endereco } from '../modelo';

/** Campos que a Receita preenche, com o nome que aparece para quem usa. */
const ROTULOS = {
  razaoSocial: 'razão social',
  nomeFantasia: 'nome fantasia',
  porte: 'porte',
  sede: 'endereço da sede',
} as const;

export interface ResultadoDaReceita {
  dados: DadosCadastrais;
  /** Campos que ficaram diferentes do cadastro atual (vazio quando já batia ou quando não havia cadastro). */
  mudou: string[];
}

/**
 * Junta os dados da Receita ao cadastro: razão social, nome fantasia, porte e endereço da sede vêm da Receita
 * quando ela traz; o resto (segmento, inscrições, usuários, origem, endereço de cobrança) fica como estava.
 */
export function aplicarDadosDaReceita(d: DadosCnpj, atual: DadosCadastrais | null): ResultadoDaReceita {
  const base: DadosCadastrais = atual ?? {
    razaoSocial: '',
    nomeFantasia: null,
    inscricaoEstadual: null,
    inscricaoMunicipal: null,
    segmento: null,
    porte: null,
    qtdUsuarios: null,
    origem: null,
    enderecos: [],
  };
  const sedeAtual = base.enderecos.find((e) => e.tipo === 'SEDE');
  const e = d.endereco;
  const sedeReceita: Endereco | undefined = e?.cep
    ? {
        tipo: 'SEDE',
        cep: e.cep,
        logradouro: e.logradouro ?? '',
        numero: e.numero ?? '',
        complemento: e.complemento,
        bairro: e.bairro,
        municipio: e.municipio ?? '',
        // Sem código IBGE da Receita, mantém o atual se for o mesmo município.
        codigoIbge: e.codigoIbge ?? (sedeAtual?.municipio === e.municipio ? (sedeAtual?.codigoIbge ?? null) : null),
        uf: e.uf ?? '',
      }
    : undefined;
  // A Receita escreve tudo em maiúsculas e sem acento: o que só difere nisso fica como está no cadastro.
  const sedeNova = sedeReceita && !mesmoEndereco(sedeReceita, sedeAtual) ? sedeReceita : undefined;
  const dados: DadosCadastrais = {
    ...base,
    razaoSocial: preferirAtual(d.razaoSocial, base.razaoSocial) ?? base.razaoSocial,
    nomeFantasia: preferirAtual(d.nomeFantasia, base.nomeFantasia) ?? base.nomeFantasia,
    porte: d.porte ?? base.porte,
    enderecos: sedeNova ? [sedeNova, ...base.enderecos.filter((x) => x.tipo !== 'SEDE')] : base.enderecos,
  };
  const mudou: string[] = [];
  if (atual) {
    if (dados.razaoSocial !== atual.razaoSocial) mudou.push(ROTULOS.razaoSocial);
    if ((dados.nomeFantasia ?? null) !== (atual.nomeFantasia ?? null)) mudou.push(ROTULOS.nomeFantasia);
    if (dados.porte !== atual.porte) mudou.push(ROTULOS.porte);
    if (sedeNova) mudou.push(ROTULOS.sede);
  }
  return { dados, mudou };
}

/** Aviso sobre a situação na Receita quando não está ATIVA (ex.: "Atenção: situação BAIXADA na Receita."). */
export function alertaDeSituacao(d: DadosCnpj): string {
  const s = d.situacaoCadastral?.toUpperCase();
  return s && s !== 'ATIVA' ? `Atenção: situação ${s} na Receita.` : '';
}

/** Endereço em uma linha, como sai no contrato (Dados da Performa). */
export function enderecoEmUmaLinha(e: DadosCnpj['endereco'] | null | undefined): string {
  if (!e) return '';
  const cep = (e.cep ?? '').replace(/\D/g, '');
  const partes = [
    [e.logradouro, e.numero].filter(Boolean).join(', '),
    e.complemento,
    e.bairro,
    [e.municipio, e.uf].filter(Boolean).join('/'),
    cep.length === 8 ? `CEP ${cep.slice(0, 5)}-${cep.slice(5)}` : null,
  ];
  return partes.filter((p) => p && p.trim()).join(', ');
}

/** Compara sem diferenciar maiúsculas, acentos e espaços extras. */
function normalizar(s: string | null | undefined): string {
  return (s ?? '').normalize('NFD').replace(/\p{Diacritic}/gu, '').replace(/\s+/g, ' ').trim().toUpperCase();
}

/** O valor da Receita, ou o atual quando os dois só diferem em maiúsculas e acentos. */
function preferirAtual(receita: string | null, atual: string | null): string | null {
  if (!receita) return null;
  return atual && normalizar(atual) === normalizar(receita) ? atual : receita;
}

function mesmoEndereco(a: Endereco, b: Endereco | undefined): boolean {
  if (!b) return false;
  const n = normalizar;
  return (
    n(a.cep).replace(/\D/g, '') === n(b.cep).replace(/\D/g, '') &&
    n(a.logradouro) === n(b.logradouro) &&
    n(a.numero) === n(b.numero) &&
    n(a.complemento) === n(b.complemento) &&
    n(a.bairro) === n(b.bairro) &&
    n(a.municipio) === n(b.municipio) &&
    n(a.uf) === n(b.uf)
  );
}
