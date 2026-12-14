/**
 * Tipos mínimos do módulo "events" (polyfill do EventEmitter do Node) que o JsSIP usa nos seus .d.ts. Evita trazer
 * @types/node inteiro para um app de navegador. Cobre só o que o softphone chama.
 */
declare module 'events' {
  type Mapa = Record<string | symbol, unknown[]>;
  export class EventEmitter<T extends Mapa = Mapa> {
    on<K extends keyof T>(evento: K, ouvinte: (...args: T[K]) => void): this;
    once<K extends keyof T>(evento: K, ouvinte: (...args: T[K]) => void): this;
    off<K extends keyof T>(evento: K, ouvinte: (...args: T[K]) => void): this;
    removeAllListeners<K extends keyof T>(evento?: K): this;
    emit<K extends keyof T>(evento: K, ...args: T[K]): boolean;
  }
}
