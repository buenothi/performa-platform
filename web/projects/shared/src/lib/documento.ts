/** Formata CPF (11 dígitos) ou CNPJ (14 dígitos) para exibição. Qualquer outra coisa volta como veio. */
export function formatarDocumento(documento: string | null | undefined): string {
  const d = (documento ?? '').replace(/\D/g, '');
  if (d.length === 14) {
    return `${d.slice(0, 2)}.${d.slice(2, 5)}.${d.slice(5, 8)}/${d.slice(8, 12)}-${d.slice(12)}`;
  }
  if (d.length === 11) {
    return `${d.slice(0, 3)}.${d.slice(3, 6)}.${d.slice(6, 9)}-${d.slice(9)}`;
  }
  return documento ?? '';
}
