import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { tap } from 'rxjs';
import { URL_LOGIN } from './sessao';

/**
 * O BFF responde 401 às chamadas de API sem sessão (em vez de redirecionar, o que o XHR não saberia seguir).
 * Aqui o SPA leva o navegador para o login.
 */
export const naoAutenticadoInterceptor: HttpInterceptorFn = (req, next) =>
  next(req).pipe(
    tap({
      error: (erro: unknown) => {
        if (erro instanceof HttpErrorResponse && erro.status === 401) {
          window.location.assign(URL_LOGIN);
        }
      },
    }),
  );
