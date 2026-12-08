import { describe, expect, it } from 'vitest';
import { classeDoStatus, formatarMoeda, pendenciasDoErro } from './contratos';

describe('contratos', () => {
  it('formata moeda em reais e mostra travessão quando não há valor', () => {
    expect(formatarMoeda(1250)).toBe('R$ 1.250,00');
    expect(formatarMoeda(null)).toBe('—');
  });

  it('lê as pendências do Problem Details de um 422', () => {
    expect(pendenciasDoErro({ error: { status: 422, pendencias: ['Sem valor: prazo'] } })).toEqual(['Sem valor: prazo']);
    expect(pendenciasDoErro({ error: { status: 409 } })).toEqual([]);
    expect(pendenciasDoErro(null)).toEqual([]);
  });

  it('dá destaque visual ao contrato ativo e ao que espera aceite', () => {
    expect(classeDoStatus('ATIVO')).toBe('ok');
    expect(classeDoStatus('AGUARDANDO_ASSINATURA')).toBe('alerta-leve');
    expect(classeDoStatus('CANCELADO')).toBe('');
  });
});
