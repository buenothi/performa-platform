import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  LOCALE_ID,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { registerLocaleData } from '@angular/common';
import localePt from '@angular/common/locales/pt';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import {
  Sessao,
  ehPaginaPublica,
  naoAutenticadoInterceptor,
  provideMaterialPerforma,
} from '@performa/shared';
import { routes } from './app.routes';

registerLocaleData(localePt);

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withComponentInputBinding()),
    // O XSRF-TOKEN (cookie do BFF) vai no header X-XSRF-TOKEN, que é o padrão do HttpClient.
    provideHttpClient(withInterceptors([naoAutenticadoInterceptor])),
    { provide: LOCALE_ID, useValue: 'pt-BR' },
    provideMaterialPerforma(),
    // Sem sessão o /me devolve 401 e o interceptor leva ao login antes de qualquer tela aparecer. A página pública
    // de captura (/conhecer) não carrega a sessão: quem chega pelo anúncio não tem conta.
    provideAppInitializer(() =>
      ehPaginaPublica(window.location.pathname)
        ? undefined
        : inject(Sessao)
            .carregar()
            .then(() => undefined),
    ),
  ],
};
