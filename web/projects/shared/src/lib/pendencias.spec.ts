import { Contato, Empresa } from './modelo';
import { pendenciasDoCadastro } from './pendencias';

const empresa = (parcial: Partial<Empresa> = {}): Empresa => ({
  id: 'e1',
  tipoPessoa: 'PJ',
  documento: '11222333000181',
  razaoSocial: 'Exemplo',
  nomeFantasia: null,
  inscricaoEstadual: null,
  inscricaoMunicipal: null,
  segmento: null,
  porte: null,
  qtdUsuarios: null,
  origem: null,
  estagio: 'LEAD',
  enderecos: [],
  criadoEm: '',
  atualizadoEm: '',
  versao: 0,
  ...parcial,
});

const contato = (papeis: Contato['papeis']): Contato => ({
  id: 'c' + papeis.join(),
  empresaId: 'e1',
  nome: 'Ana',
  cpf: null,
  email: 'ana@x.com',
  telefone: null,
  whatsapp: null,
  cargo: null,
  papeis,
  usuario: false,
  consentimentoComunicacaoEm: null,
  criadoEm: '',
  atualizadoEm: '',
  versao: 0,
});

describe('pendenciasDoCadastro', () => {
  it('cadastro vazio tem tudo pendente', () => {
    expect(pendenciasDoCadastro(empresa(), []).filter((p) => !p.ok).map((p) => p.id)).toEqual([
      'sede',
      'usuarios',
      'focal',
      'signatario',
    ]);
  });

  it('sede sem código IBGE ainda é pendência, com a dica certa', () => {
    const sede = {
      tipo: 'SEDE' as const,
      cep: '01310100',
      logradouro: 'Av. Paulista',
      numero: '1000',
      complemento: null,
      bairro: null,
      municipio: 'São Paulo',
      codigoIbge: null,
      uf: 'SP',
    };
    const p = pendenciasDoCadastro(empresa({ enderecos: [sede] }), []).find((x) => x.id === 'sede')!;
    expect(p.ok).toBe(false);
    expect(p.acao).toContain('CEP');
    expect(p.acao).not.toContain('IBGE');
  });

  it('pendências da ficha apontam o campo do formulário', () => {
    const lista = pendenciasDoCadastro(empresa(), []);
    expect(lista.find((p) => p.id === 'sede')?.campo).toBe('sede-cep');
    expect(lista.find((p) => p.id === 'usuarios')?.campo).toBe('qtd-usuarios');
  });

  it('com sede, usuários, focal e signatário está tudo ok', () => {
    const sede = {
      tipo: 'SEDE' as const,
      cep: '01310100',
      logradouro: 'Av. Paulista',
      numero: '1000',
      complemento: null,
      bairro: null,
      municipio: 'São Paulo',
      codigoIbge: '3550308',
      uf: 'SP',
    };
    const lista = pendenciasDoCadastro(empresa({ enderecos: [sede], qtdUsuarios: 12 }), [
      contato(['FOCAL']),
      contato(['SIGNATARIO', 'DECISOR']),
    ]);
    expect(lista.every((p) => p.ok)).toBe(true);
  });
});
