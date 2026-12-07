import { Contato, Empresa } from './modelo';

export interface Pendencia {
  /** Identificador estável, para links e testes. */
  id: 'sede' | 'usuarios' | 'focal' | 'signatario';
  rotulo: string;
  /** O que fazer quando não está ok. */
  acao: string;
  ok: boolean;
  /** Onde se resolve: dados da empresa ou contatos. */
  onde: 'empresa' | 'contatos';
}

/**
 * O que o cadastro precisa ter antes de um contrato. Faturamento entra aqui quando o módulo chegar.
 * A regra de FOCAL e SIGNATARIO vem do modelo de dados do projeto.
 */
export function pendenciasDoCadastro(empresa: Empresa, contatos: Contato[]): Pendencia[] {
  const sede = empresa.enderecos.find((e) => e.tipo === 'SEDE');
  const tem = (papel: string) => contatos.some((c) => c.papeis.includes(papel as never));
  return [
    {
      id: 'sede',
      rotulo: 'Endereço da sede',
      acao: sede && !sede.codigoIbge ? 'Busque o CEP para trazer o código IBGE' : 'Informe o endereço da sede',
      ok: !!sede?.codigoIbge,
      onde: 'empresa',
    },
    {
      id: 'usuarios',
      rotulo: 'Quantidade de usuários',
      acao: 'Informe quantas pessoas vão usar',
      ok: (empresa.qtdUsuarios ?? 0) > 0,
      onde: 'empresa',
    },
    { id: 'focal', rotulo: 'Ponto focal', acao: 'Marque um contato como ponto focal', ok: tem('FOCAL'), onde: 'contatos' },
    {
      id: 'signatario',
      rotulo: 'Signatário do contrato',
      acao: 'Marque quem assina o contrato',
      ok: tem('SIGNATARIO'),
      onde: 'contatos',
    },
  ];
}
