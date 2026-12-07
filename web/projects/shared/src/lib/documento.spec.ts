import { cpfValido, documentoValido, formatarCep, formatarDocumento, formatarTelefone } from './documento';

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

describe('formatos e validação', () => {
  it('formata CEP e telefone', () => {
    expect(formatarCep('01310100')).toBe('01310-100');
    expect(formatarTelefone('11988887777')).toBe('(11) 98888-7777');
    expect(formatarTelefone('1133334444')).toBe('(11) 3333-4444');
  });

  it('valida CNPJ e CPF pelos dígitos', () => {
    expect(documentoValido('11.222.333/0001-81')).toBe(true);
    expect(documentoValido('11.222.333/0001-82')).toBe(false);
    expect(documentoValido('529.982.247-25')).toBe(true);
    expect(cpfValido('111.111.111-11')).toBe(false);
    expect(documentoValido('123')).toBe(false);
  });
});
