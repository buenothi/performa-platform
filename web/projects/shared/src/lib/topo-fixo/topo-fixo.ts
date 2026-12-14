import { DestroyRef, Directive, ElementRef, inject } from '@angular/core';

/** Quem escreveu por último a altura: na troca de rota a tela nova nasce antes de a antiga sumir. */
let dono: HTMLElement | null = null;

/**
 * Topo fixo de uma tela: título do módulo, botões e abas ficam presos no alto enquanto o conteúdo (tabelas,
 * painéis) rola por baixo. Uso: {@code <div pfTopoFixo><h1>…</h1><nav mat-tab-nav-bar>…</nav></div>}.
 *
 * O estilo está em {@code styles/_base.scss} (.pf-topo-fixo). A diretiva publica a altura do topo em
 * {@code --pf-topo-fixo}, no {@code <html>}, para o que também gruda na tela (painéis laterais, abas de um
 * mat-tab-group) parar logo abaixo dele e para o navegador não esconder um campo focado atrás do topo.
 */
@Directive({
  selector: '[pfTopoFixo]',
  host: { class: 'pf-topo-fixo' },
})
export class TopoFixo {
  constructor() {
    const el = inject(ElementRef<HTMLElement>).nativeElement as HTMLElement;
    const raiz = document.documentElement;
    const medir = () => {
      dono = el;
      raiz.style.setProperty('--pf-topo-fixo', `${Math.ceil(el.getBoundingClientRect().height)}px`);
    };
    const observador = new ResizeObserver(medir);
    observador.observe(el);
    // A linha embaixo do topo só aparece quando há conteúdo passando por trás dele.
    const aoRolar = () => el.classList.toggle('rolado', window.scrollY > 0);
    window.addEventListener('scroll', aoRolar, { passive: true });
    aoRolar();
    inject(DestroyRef).onDestroy(() => {
      observador.disconnect();
      window.removeEventListener('scroll', aoRolar);
      if (dono === el) {
        dono = null;
        raiz.style.removeProperty('--pf-topo-fixo');
      }
    });
  }
}
