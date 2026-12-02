import { formatarDocumento } from './documento';

describe('formatarDocumento', () => {
  it('formata CNPJ', () => {
    expect(formatarDocumento('11222333000181')).toBe('11.222.333/0001-81');
  });

  it('formata CPF', () => {
    expect(formatarDocumento('52998224725')).toBe('529.982.247-25');
  });

  it('devolve o que não reconhece', () => {
    expect(formatarDocumento('123')).toBe('123');
    expect(formatarDocumento(null)).toBe('');
  });
});
