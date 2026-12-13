import { DadosCadastrais, DadosCnpj } from '../modelo';
import { alertaDeSituacao, aplicarDadosDaReceita, enderecoEmUmaLinha } from './receita';

const receita: DadosCnpj = {
  cnpj: '11222333000181',
  razaoSocial: 'EXEMPLO ADVOGADOS LTDA',
  nomeFantasia: null,
  porte: 'EPP',
  situacaoCadastral: 'ATIVA',
  endereco: {
    cep: '01310100',
    logradouro: 'AVENIDA PAULISTA',
    numero: '1000',
    complemento: 'CONJ 51',
    bairro: 'BELA VISTA',
    municipio: 'SAO PAULO',
    codigoIbge: '3550308',
    uf: 'SP',
  },
  fonte: 'BrasilAPI',
};

const atual: DadosCadastrais = {
  razaoSocial: 'Exemplo Advogados',
  nomeFantasia: 'Exemplo',
  inscricaoEstadual: null,
  inscricaoMunicipal: '123',
  segmento: 'ADVOCACIA',
  porte: 'EPP',
  qtdUsuarios: 12,
  origem: 'INDICACAO',
  enderecos: [
    { tipo: 'SEDE', cep: '01310100', logradouro: 'AVENIDA PAULISTA', numero: '1000', complemento: 'CONJ 51', bairro: 'BELA VISTA', municipio: 'SAO PAULO', codigoIbge: '3550308', uf: 'SP' },
    { tipo: 'COBRANCA', cep: '04538133', logradouro: 'Av. Faria Lima', numero: '3477', complemento: null, bairro: 'Itaim', municipio: 'São Paulo', codigoIbge: '3550308', uf: 'SP' },
  ],
};

describe('dados da Receita', () => {
  it('monta o cadastro novo a partir da Receita', () => {
    const r = aplicarDadosDaReceita(receita, null);
    expect(r.dados.razaoSocial).toBe('EXEMPLO ADVOGADOS LTDA');
    expect(r.dados.enderecos).toHaveLength(1);
    expect(r.dados.enderecos[0].tipo).toBe('SEDE');
    expect(r.mudou).toEqual([]);
  });

  it('atualiza só o que a Receita traz e diz o que mudou', () => {
    const r = aplicarDadosDaReceita(receita, atual);
    expect(r.dados.razaoSocial).toBe('EXEMPLO ADVOGADOS LTDA');
    expect(r.dados.nomeFantasia).toBe('Exemplo'); // a Receita não tem: fica o atual
    expect(r.dados.segmento).toBe('ADVOCACIA');
    expect(r.dados.inscricaoMunicipal).toBe('123');
    expect(r.dados.enderecos.find((e) => e.tipo === 'COBRANCA')?.numero).toBe('3477');
    expect(r.mudou).toEqual(['razão social']);
  });

  it('não troca o que só difere em maiúsculas e acentos', () => {
    const r = aplicarDadosDaReceita({ ...receita, razaoSocial: 'EXEMPLO ADVOGADOS' }, { ...atual, razaoSocial: 'Exemplo Advogados' });
    expect(r.dados.razaoSocial).toBe('Exemplo Advogados');
    expect(r.mudou).toEqual([]);
    const comAcento = { ...atual, enderecos: [{ ...atual.enderecos[0], municipio: 'São Paulo', bairro: 'Bela Vista' }] };
    expect(aplicarDadosDaReceita(receita, comAcento).dados.enderecos[0].municipio).toBe('São Paulo');
  });

  it('percebe a mudança de endereço da sede e mantém o código IBGE do mesmo município', () => {
    const r = aplicarDadosDaReceita(
      { ...receita, razaoSocial: atual.razaoSocial, endereco: { ...receita.endereco, numero: '2000', codigoIbge: null } },
      atual,
    );
    expect(r.mudou).toEqual(['endereço da sede']);
    expect(r.dados.enderecos.find((e) => e.tipo === 'SEDE')?.codigoIbge).toBe('3550308');
  });

  it('avisa quando a situação não é ativa', () => {
    expect(alertaDeSituacao(receita)).toBe('');
    expect(alertaDeSituacao({ ...receita, situacaoCadastral: 'BAIXADA' })).toContain('BAIXADA');
  });

  it('escreve o endereço em uma linha para o contrato', () => {
    expect(enderecoEmUmaLinha(receita.endereco)).toBe(
      'AVENIDA PAULISTA, 1000, CONJ 51, BELA VISTA, SAO PAULO/SP, CEP 01310-100',
    );
  });
});
