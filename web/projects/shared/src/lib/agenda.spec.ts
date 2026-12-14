import { EventoDeAgenda, diasDaSemana, inicioDaSemana } from './agenda';

const evento = (id: string, inicio: string, fim: string, diaInteiro = false): EventoDeAgenda => ({
  provedor: 'GOOGLE', id, titulo: id, inicio, fim, diaInteiro, local: null, linkDaReuniao: null, link: null,
});

describe('agenda', () => {
  it('a semana começa na segunda-feira', () => {
    const domingo = new Date(2026, 11, 20, 15, 0);
    expect(inicioDaSemana(domingo)).toEqual(new Date(2026, 11, 14));
    expect(inicioDaSemana(new Date(2026, 11, 14, 0, 0))).toEqual(new Date(2026, 11, 14));
  });

  it('põe cada evento no seu dia, com os de dia inteiro primeiro e o fim exclusivo', () => {
    const segunda = new Date(2026, 11, 14);
    const dias = diasDaSemana(segunda, [
      evento('reuniao', new Date(2026, 11, 14, 10).toISOString(), new Date(2026, 11, 14, 11).toISOString()),
      evento('feriado', new Date(2026, 11, 14).toISOString(), new Date(2026, 11, 15).toISOString(), true),
      evento('viagem', new Date(2026, 11, 16, 20).toISOString(), new Date(2026, 11, 17, 9).toISOString()),
    ]);
    expect(dias.length).toBe(7);
    expect(dias[0].eventos.map((e) => e.id)).toEqual(['feriado', 'reuniao']);
    expect(dias[1].eventos).toEqual([]);
    expect(dias[2].eventos.map((e) => e.id)).toEqual(['viagem']);
    expect(dias[3].eventos.map((e) => e.id)).toEqual(['viagem']);
  });
});
