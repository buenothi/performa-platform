import { diasDesde, origemDoCanal, prazo } from './vendas';

describe('vendas', () => {
  it('leva o canal do lead para a origem da empresa', () => {
    expect(origemDoCanal('LINKEDIN')).toBe('REDES_SOCIAIS');
    expect(origemDoCanal('INSTAGRAM')).toBe('REDES_SOCIAIS');
    expect(origemDoCanal('INDICACAO')).toBe('INDICACAO');
    expect(origemDoCanal('GOOGLE')).toBe('SITE');
    expect(origemDoCanal('EVENTO')).toBe('OUTRO');
  });

  it('classifica o prazo da tarefa', () => {
    const agora = new Date(2026, 11, 13, 10, 0);
    expect(prazo(new Date(2026, 11, 13, 9, 0).toISOString(), agora)).toBe('ATRASADA');
    expect(prazo(new Date(2026, 11, 13, 18, 0).toISOString(), agora)).toBe('HOJE');
    expect(prazo(new Date(2026, 11, 14, 9, 0).toISOString(), agora)).toBe('PROXIMA');
  });

  it('conta dias inteiros', () => {
    const agora = Date.parse('2026-12-13T12:00:00Z');
    expect(diasDesde('2026-12-10T13:00:00Z', agora)).toBe(2);
    expect(diasDesde('2026-12-14T00:00:00Z', agora)).toBe(0);
  });
});
