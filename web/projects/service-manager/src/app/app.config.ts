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
import { DISCADOR, Sessao, naoAutenticadoInterceptor, provideMaterialPerforma } from '@performa/shared';
import { Softphone } from './telefonia/softphone';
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
    // O telefone dos contatos liga pelo softphone (quando o ramal está pronto).
    { provide: DISCADOR, useExisting: Softphone },
    // Sem sessão o /me devolve 401 e o interceptor leva ao login antes de qualquer tela aparecer.
    provideAppInitializer(() => inject(Sessao).carregar().then(() => undefined)),
  ],
};
