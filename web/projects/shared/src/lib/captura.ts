import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Caminho da página pública de captura no Smart Cloud (sem login). */
export const PAGINA_DE_CAPTURA = '/conhecer';

/** Parâmetros UTM de onde o lead veio. Na API, {@code Lead.origem}. */
export interface OrigemDoLead {
  utmSource: string | null;
  utmMedium: string | null;
  utmCampaign: string | null;
  utmContent: string | null;
}

/** O que a página pública envia. {@code website} é o campo isca: fica escondido e tem que ir vazio. */
export interface FormularioDeCaptura extends Partial<OrigemDoLead> {
  nome: string;
  whatsapp: string;
  email: string | null;
  website: string;
}

/** Atalhos do gerador de links (Vendas > Captura): a rede e o tipo de tráfego viram utm_source e utm_medium. */
export interface AtalhoDeLink {
  rotulo: string;
  source: string;
  medium: string;
}

export const ATALHOS_DE_LINK: AtalhoDeLink[] = [
  { rotulo: 'Instagram: link da bio', source: 'instagram', medium: 'bio' },
  { rotulo: 'Instagram: anúncio', source: 'instagram', medium: 'cpc' },
  { rotulo: 'Instagram: stories', source: 'instagram', medium: 'stories' },
  { rotulo: 'Facebook: post da página', source: 'facebook', medium: 'social' },
  { rotulo: 'Facebook: anúncio', source: 'facebook', medium: 'cpc' },
  { rotulo: 'LinkedIn: post', source: 'linkedin', medium: 'social' },
  { rotulo: 'LinkedIn: anúncio', source: 'linkedin', medium: 'cpc' },
  { rotulo: 'WhatsApp: status ou grupo', source: 'whatsapp', medium: 'mensagem' },
  { rotulo: 'Google: anúncio', source: 'google', medium: 'cpc' },
];

/** "Clínicas Dezembro/26" vira "clinicas-dezembro-26": sem acento nem espaço, para o link não quebrar. */
export function slug(texto: string | null | undefined): string {
  return (texto ?? '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 80);
}

/** Link da página de captura com os UTMs (os vazios ficam de fora). */
export function linkDeCaptura(
  base: string,
  utm: { source: string; medium: string; campaign?: string | null; content?: string | null },
): string {
  const url = new URL(PAGINA_DE_CAPTURA, base);
  url.searchParams.set('utm_source', utm.source);
  url.searchParams.set('utm_medium', utm.medium);
  const campanha = slug(utm.campaign);
  if (campanha) url.searchParams.set('utm_campaign', campanha);
  const conteudo = slug(utm.content);
  if (conteudo) url.searchParams.set('utm_content', conteudo);
  return url.toString();
}

/** Lê os UTMs do endereço da página (o que veio no link da bio ou do anúncio). */
export function utmDoEndereco(search: string): OrigemDoLead {
  const p = new URLSearchParams(search);
  const v = (nome: string) => p.get(nome)?.trim().slice(0, 150) || null;
  return {
    utmSource: v('utm_source'),
    utmMedium: v('utm_medium'),
    utmCampaign: v('utm_campaign'),
    utmContent: v('utm_content'),
  };
}

/**
 * Endereço do Smart Cloud visto do Service Manager, para montar os links: manager. vira smartcloud. em produção, e
 * as portas locais do Service Manager (4200 no ng serve, 8081 no BFF) viram as do Smart Cloud (4201, 8082).
 */
export function enderecoDoSmartCloud(origem: string): string {
  const url = new URL(origem);
  if (url.hostname.startsWith('manager.')) {
    url.hostname = 'smartcloud.' + url.hostname.slice('manager.'.length);
    return url.origin;
  }
  if (url.hostname === 'localhost' || url.hostname === '127.0.0.1') {
    url.port = url.port === '8081' ? '8082' : '4201';
    return url.origin;
  }
  return 'https://smartcloud.performacloud.com.br';
}

/** Envio da página pública (sem sessão; o BFF do Smart Cloud repassa sem token). */
@Injectable({ providedIn: 'root' })
export class CapturaApi {
  private readonly http = inject(HttpClient);

  enviar(formulario: FormularioDeCaptura): Observable<{ mensagem: string }> {
    return this.http.post<{ mensagem: string }>('/api/v1/publico/leads', formulario);
  }
}

/** A página aberta é a de captura (pública): o Smart Cloud não carrega a sessão nem a moldura do portal. */
export function ehPaginaPublica(caminho: string): boolean {
  return caminho === PAGINA_DE_CAPTURA || caminho.startsWith(PAGINA_DE_CAPTURA + '/');
}

/** Formata o WhatsApp enquanto a pessoa digita: (11) 99999-8888. */
export function mascaraDeWhatsapp(valor: string): string {
  const d = valor.replace(/\D/g, '').slice(0, 11);
  if (d.length <= 2) return d.length ? `(${d}` : '';
  if (d.length <= 6) return `(${d.slice(0, 2)}) ${d.slice(2)}`;
  if (d.length <= 10) return `(${d.slice(0, 2)}) ${d.slice(2, 6)}-${d.slice(6)}`;
  return `(${d.slice(0, 2)}) ${d.slice(2, 7)}-${d.slice(7)}`;
}
