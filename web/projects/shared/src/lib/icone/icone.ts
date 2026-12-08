import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

/**
 * Ícones dos módulos, desenhados em SVG inline: não dependem de fonte externa nem de CDN.
 * Traços do Material Symbols Outlined (Google, licença Apache 2.0), peso 400, viewBox 0 -960 960 960.
 * Para um módulo novo, acrescente o nome aqui e use {@code <pf-icone nome="...">} no menu e no título.
 */
export const ICONES_DE_MODULO = {
  /** Material Symbols “home”. */
  inicio: 'M220-180h150v-250h220v250h150v-390L480-765 220-570v390Zm-60 60v-480l320-240 320 240v480H530v-250H430v250H160Zm320-353Z',
  /** Material Symbols “domain”. */
  empresa: 'M80-120v-720h390v165h410v555H80Zm60-60h105v-105H140v105Zm0-165h105v-105H140v105Zm0-165h105v-105H140v105Zm0-165h105v-105H140v105Zm165 495h105v-105H305v105Zm0-165h105v-105H305v105Zm0-165h105v-105H305v105Zm0-165h105v-105H305v105Zm165 495h350v-435H470v105h80v60h-80v105h80v60h-80v105Zm185-270v-60h60v60h-60Zm0 165v-60h60v60h-60Z',
  /** Material Symbols “contacts”. */
  contatos: 'M144-40v-60h672v60H144Zm0-820v-60h672v60H144Zm336 416q50 0 84-34t34-84q0-50-34-84t-84-34q-50 0-84 34t-34 84q0 50 34 84t84 34ZM132-160q-24 0-42-18t-18-42v-520q0-26 18-43t42-17h696q24 0 42 18t18 42v520q0 24-18 42t-42 18H132Zm88-60q51-63 121-94.5T479.5-346q68.5 0 140 31.5T740-220h88v-520H132v520h88Zm94 0h334q-31-30-72.5-48T480-286q-54 0-94.5 18T314-220Zm125.5-301Q423-538 423-562t16.34-41q16.34-17 40.5-17t40.66 17q16.5 17 16.5 41t-16.34 41q-16.34 17-40.5 17t-40.66-17Zm40.5 41Z',
  /** Material Symbols “contract”. */
  contratos: 'M225-80q-43.75 0-74.37-30.63Q120-141.25 120-185v-135h120v-560h600v695q0 43.75-30.62 74.37Q778.75-80 735-80H225Zm509.91-60Q754-140 767-152.94q13-12.94 13-32.06v-635H300v500h390v135q0 19.12 12.91 32.06 12.91 12.94 32 12.94ZM360-640v-60h360v60H360Zm0 120v-60h360v60H360ZM224-140h406v-120H180v75q0 19.12 13 32.06Q206-140 224-140Zm0 0h-44 450-406Z',
  /** Material Symbols “contract_edit”. */
  modelos: 'M360-640v-60h360v60H360Zm0 120v-60h360v60H360Zm140 380H180h320Zm0 60H225q-43.75 0-74.37-30.63Q120-141.25 120-185v-135h120v-560h600v381q-15-2-30.37-.03-15.38 1.97-29.63 7.03v-328H300v500h292l-60 60H180v75q0 19.12 13 32.06Q206-140 224-140h276v60Zm60 0v-123l221-220q9-9 20-13t22-4q12 0 23 4.5t20 13.5l37 37q9 9 13 20t4 22q0 11-4.5 22.5T902.09-300L683-80H560Zm300-263-37-37 37 37ZM620-140h38l121-122-18-19-19-18-122 121v38Zm141-141-19-18 37 37-18-19Z',
} as const;

export type NomeDoIcone = keyof typeof ICONES_DE_MODULO;

/**
 * Ícone decorativo (aria-hidden): o texto ao lado é quem nomeia o módulo. Herda a cor do texto;
 * o tamanho vem de {@code --pf-icone} (padrão 1.25em).
 */
@Component({
  selector: 'pf-icone',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<svg viewBox="0 -960 960 960" aria-hidden="true" focusable="false"><path fill="currentColor" [attr.d]="d()" /></svg>`,
  styles: `
    :host { display: inline-flex; flex: none; box-sizing: content-box; width: var(--pf-icone, 1.25em); height: var(--pf-icone, 1.25em); }
    svg { width: 100%; height: 100%; display: block; }
  `,
})
export class Icone {
  readonly nome = input.required<NomeDoIcone>();
  protected readonly d = computed(() => ICONES_DE_MODULO[this.nome()]);
}
