import { enderecoDoSmartCloud, linkDeCaptura, slug, utmDoEndereco } from './captura';

describe('captura', () => {
  it('monta o link com os UTMs, sem acento nem espaço', () => {
    expect(
      linkDeCaptura('https://smartcloud.performacloud.com.br', {
        source: 'instagram',
        medium: 'bio',
        campaign: 'Clínicas Dezembro/26',
        content: '',
      }),
    ).toBe(
      'https://smartcloud.performacloud.com.br/conhecer?utm_source=instagram&utm_medium=bio&utm_campaign=clinicas-dezembro-26',
    );
    expect(slug('  Ação: Black Friday!! ')).toBe('acao-black-friday');
  });

  it('lê os UTMs do endereço', () => {
    expect(
      utmDoEndereco('?utm_source=facebook&utm_medium=cpc&utm_campaign=natal&fbclid=x'),
    ).toEqual({
      utmSource: 'facebook',
      utmMedium: 'cpc',
      utmCampaign: 'natal',
      utmContent: null,
    });
    expect(utmDoEndereco('').utmSource).toBeNull();
  });

  it('acha o Smart Cloud a partir do Service Manager', () => {
    expect(enderecoDoSmartCloud('https://manager.performacloud.com.br')).toBe(
      'https://smartcloud.performacloud.com.br',
    );
    expect(enderecoDoSmartCloud('http://localhost:4200')).toBe('http://localhost:4201');
    expect(enderecoDoSmartCloud('http://localhost:8081')).toBe('http://localhost:8082');
  });
});

describe('página pública', () => {
  it('reconhece a rota de captura', async () => {
    const { ehPaginaPublica } = await import('./captura');
    expect(ehPaginaPublica('/conhecer')).toBe(true);
    expect(ehPaginaPublica('/conhecer/obrigado')).toBe(true);
    expect(ehPaginaPublica('/conhecerx')).toBe(false);
    expect(ehPaginaPublica('/')).toBe(false);
  });

  it('formata o WhatsApp enquanto digita', async () => {
    const { mascaraDeWhatsapp } = await import('./captura');
    expect(mascaraDeWhatsapp('11')).toBe('(11');
    expect(mascaraDeWhatsapp('119999')).toBe('(11) 9999');
    expect(mascaraDeWhatsapp('1133334444')).toBe('(11) 3333-4444');
    expect(mascaraDeWhatsapp('11999998888')).toBe('(11) 99999-8888');
    expect(mascaraDeWhatsapp('(11) 99999-88889')).toBe('(11) 99999-8888');
  });
});
