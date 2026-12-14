import { EmpresaNoPainel, NumerosDoPainel, linhasDoFunil, passaNoFiltro } from './painel';

const limites = { diasParada: 14, diasSemAceite: 7 };

function empresa(parcial: Partial<EmpresaNoPainel>): EmpresaNoPainel {
  return {
    id: 'e', razaoSocial: 'Empresa', nomeFantasia: null, estagio: 'PROPOSTA', responsavelId: 'u1',
    atualizadoEm: '2026-12-01T00:00:00Z', diasParada: 3, pendencias: [], comQuem: 'TIME', proximoPasso: 'CRIAR_CONTRATO',
    contrato: null, ...parcial,
  };
}

describe('painel', () => {
  it('filtra contrato sem aceite pelo prazo e ignora o assinado', () => {
    const contrato = { id: 'c', numero: 'PC-1', desde: '', vigenciaInicio: null };
    expect(passaNoFiltro(empresa({ contrato: { ...contrato, status: 'AGUARDANDO_ASSINATURA', diasNoStatus: 7 } }), 'SEM_ACEITE', limites)).toBe(true);
    expect(passaNoFiltro(empresa({ contrato: { ...contrato, status: 'AGUARDANDO_ASSINATURA', diasNoStatus: 6 } }), 'SEM_ACEITE', limites)).toBe(false);
    expect(passaNoFiltro(empresa({ contrato: { ...contrato, status: 'ASSINADO', diasNoStatus: 30 } }), 'SEM_ACEITE', limites)).toBe(false);
  });

  it('filtra paradas, sem responsável e com quem está', () => {
    expect(passaNoFiltro(empresa({ diasParada: 14 }), 'PARADAS', limites)).toBe(true);
    expect(passaNoFiltro(empresa({ diasParada: 13 }), 'PARADAS', limites)).toBe(false);
    expect(passaNoFiltro(empresa({ responsavelId: null }), 'SEM_RESPONSAVEL', limites)).toBe(true);
    expect(passaNoFiltro(empresa({ comQuem: 'CLIENTE' }), 'CLIENTE', limites)).toBe(true);
    expect(passaNoFiltro(empresa({ comQuem: 'CLIENTE' }), 'TIME', limites)).toBe(false);
  });

  it('monta o funil com a largura relativa e marca o estágio mais lento', () => {
    const n = {
      porEstagio: { LEAD: 10, DIAGNOSTICO: 5, PROPOSTA: 4, ATIVO: 2 },
      tempoMedioPorEstagio: { LEAD: 3, DIAGNOSTICO: 6, PROPOSTA: 11, ATIVO: 90 },
    } as unknown as NumerosDoPainel;
    const linhas = linhasDoFunil(n);
    expect(linhas.map((l) => l.estagio)).toEqual(['LEAD', 'DIAGNOSTICO', 'PROPOSTA', 'ONBOARDING', 'ATIVO']);
    expect(linhas[0].largura).toBe(100);
    expect(linhas[1].largura).toBe(50);
    expect(linhas[3].empresas).toBe(0);
    expect(linhas.filter((l) => l.maisLento).map((l) => l.estagio)).toEqual(['PROPOSTA']);
    expect(linhas[4].tempoMedio).toBeNull();
  });
});
