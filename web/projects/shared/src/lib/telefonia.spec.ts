import { describe, expect, it } from 'vitest';
import { numeroParaDiscar } from './telefonia';

describe('numeroParaDiscar', () => {
  it('ramal e número digitado vão como estão', () => {
    expect(numeroParaDiscar('2001', '0', false)).toBe('2001');
    expect(numeroParaDiscar('(11) 99999-8888', null, true)).toBe('11999998888');
  });

  it('número de fora ganha o prefixo da central, sem o 55', () => {
    expect(numeroParaDiscar('11999998888', '0', true)).toBe('011999998888');
    expect(numeroParaDiscar('+5511999998888', '0', true)).toBe('011999998888');
  });
});
