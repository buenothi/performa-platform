package br.com.performacloud.platform.core.clientes.internal.adaptadores.consulta;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais;
import br.com.performacloud.platform.core.clientes.internal.dominio.Documento;
import br.com.performacloud.platform.core.clientes.internal.dominio.TipoPessoa;

/**
 * Implementa a porta {@link ConsultasCadastrais} com uma lista de provedores públicos em ordem de preferência.
 * <ul>
 * <li>Se um provedor não responde (fora do ar, lento, limite de uso), tenta o próximo e deixa esse de lado por um
 * tempo ({@code pausaAposFalha}), para não pagar o prazo dele de novo a cada consulta.</li>
 * <li>Guarda as respostas por um tempo (CNPJ um dia, CEP um mês por padrão): a mesma empresa costuma ser consultada
 * duas vezes seguidas (Nova empresa e depois Editar) e os provedores gratuitos limitam consultas por minuto.</li>
 * <li>Se o provedor do CNPJ não trouxe o código IBGE (ReceitaWS), completa pelo CEP, porque a NFS-e exige.</li>
 * </ul>
 */
class ConsultaComAlternativas implements ConsultasCadastrais {

    private static final Logger log = LoggerFactory.getLogger(ConsultaComAlternativas.class);
    private static final int MAXIMO_NO_CACHE = 5_000;

    private final List<ProvedorDeCnpj> provedoresCnpj;
    private final List<ProvedorDeCep> provedoresCep;
    private final Clock relogio;
    private final Duration pausaAposFalha;
    private final Cache<DadosCnpj> cacheCnpj;
    private final Cache<DadosCep> cacheCep;
    private final Map<String, Instant> pausados = new ConcurrentHashMap<>();

    ConsultaComAlternativas(List<ProvedorDeCnpj> provedoresCnpj, List<ProvedorDeCep> provedoresCep, Clock relogio,
                            Duration pausaAposFalha, Duration validadeCnpj, Duration validadeCep) {
        if (provedoresCnpj.isEmpty() || provedoresCep.isEmpty()) {
            throw new IllegalArgumentException("Configure ao menos um provedor de CNPJ e um de CEP");
        }
        this.provedoresCnpj = List.copyOf(provedoresCnpj);
        this.provedoresCep = List.copyOf(provedoresCep);
        this.relogio = relogio;
        this.pausaAposFalha = pausaAposFalha;
        this.cacheCnpj = new Cache<>(validadeCnpj);
        this.cacheCep = new Cache<>(validadeCep);
    }

    @Override
    public DadosCnpj consultarCnpj(String cnpjInformado) {
        Documento documento = new Documento(cnpjInformado);
        if (documento.tipo() != TipoPessoa.PJ) {
            throw new IllegalArgumentException("Informe um CNPJ");
        }
        String cnpj = documento.numero();
        DadosCnpj guardado = cacheCnpj.ler(cnpj);
        if (guardado != null) {
            return guardado;
        }
        DadosCnpj d = tentar(provedoresCnpj, ProvedorDeCnpj::nome, p -> p.consultar(cnpj), r -> true, "CNPJ");
        d = completarCodigoIbge(d);
        cacheCnpj.guardar(cnpj, d);
        return d;
    }

    @Override
    public DadosCep consultarCep(String cepInformado) {
        String cep = cepInformado == null ? "" : cepInformado.replaceAll("\\D", "");
        if (cep.length() != 8) {
            throw new IllegalArgumentException("CEP deve ter 8 dígitos");
        }
        DadosCep guardado = cacheCep.ler(cep);
        if (guardado != null) {
            return guardado;
        }
        // Resposta sem código IBGE é incompleta: fica de reserva enquanto os outros provedores são tentados.
        DadosCep d = tentar(provedoresCep, ProvedorDeCep::nome, p -> p.consultar(cep), d1 -> d1.codigoIbge() != null,
                "CEP");
        cacheCep.guardar(cep, d);
        return d;
    }

    private DadosCnpj completarCodigoIbge(DadosCnpj d) {
        DadosCep e = d.endereco();
        if (e == null || e.codigoIbge() != null || e.cep() == null || e.cep().length() != 8) {
            return d;
        }
        try {
            String codigo = consultarCep(e.cep()).codigoIbge();
            return codigo == null ? d : d.comEndereco(e.comCodigoIbge(codigo));
        } catch (RuntimeException ex) {
            return d; // Sem o código o cadastro segue; a pendência "Confirme o CEP da sede" avisa depois.
        }
    }

    /**
     * Tenta os provedores em ordem. Devolve a primeira resposta completa ou, sem nenhuma, a primeira incompleta. Se
     * nenhum respondeu, é "não encontrado" quando ao menos um disse que não existe, e "indisponível" quando todos
     * falharam.
     */
    private <P, R> R tentar(List<P> provedores, Function<P, String> nome, Function<P, R> consulta,
                            Predicate<R> completa, String oQue) {
        List<P> ativos = new ArrayList<>();
        for (P p : provedores) {
            if (!pausado(nome.apply(p) + ":" + oQue)) {
                ativos.add(p);
            }
        }
        if (ativos.isEmpty()) {
            ativos.addAll(provedores); // Todos em pausa: melhor tentar de novo do que falhar sem tentar.
        }
        boolean alguemDisseQueNaoExiste = false;
        R reserva = null;
        for (P p : ativos) {
            String chave = nome.apply(p) + ":" + oQue;
            try {
                R r = consulta.apply(p);
                pausados.remove(chave);
                if (completa.test(r)) {
                    return r;
                }
                if (reserva == null) {
                    reserva = r;
                }
            } catch (ConsultaException e) {
                if (e.naoEncontrado()) {
                    alguemDisseQueNaoExiste = true;
                } else {
                    log.warn("Consulta de {} em {} falhou: {}", oQue, nome.apply(p), e.getMessage());
                    pausar(chave);
                }
            }
        }
        if (reserva != null) {
            return reserva;
        }
        if (alguemDisseQueNaoExiste) {
            throw new ConsultaException(true, oQue + " não encontrado");
        }
        throw new ConsultaException(false, "A consulta de " + oQue + " não respondeu agora. Preencha os dados à mão.");
    }

    private boolean pausado(String chave) {
        Instant ate = pausados.get(chave);
        return ate != null && relogio.instant().isBefore(ate);
    }

    private void pausar(String chave) {
        if (!pausaAposFalha.isZero()) {
            pausados.put(chave, relogio.instant().plus(pausaAposFalha));
        }
    }

    /** Cache em memória com validade. Pequeno de propósito: some no restart e não guarda dado pessoal (só CNPJ/CEP). */
    private final class Cache<V> {

        private record Entrada<V>(V valor, Instant expiraEm) {
        }

        private final Duration validade;
        private final Map<String, Entrada<V>> mapa = new ConcurrentHashMap<>();

        Cache(Duration validade) {
            this.validade = validade;
        }

        V ler(String chave) {
            Entrada<V> e = mapa.get(chave);
            if (e == null) {
                return null;
            }
            if (!relogio.instant().isBefore(e.expiraEm())) {
                mapa.remove(chave);
                return null;
            }
            return e.valor();
        }

        void guardar(String chave, V valor) {
            if (validade.isZero()) {
                return;
            }
            if (mapa.size() >= MAXIMO_NO_CACHE) {
                Instant agora = relogio.instant();
                mapa.values().removeIf(e -> !agora.isBefore(e.expiraEm()));
                if (mapa.size() >= MAXIMO_NO_CACHE) {
                    mapa.clear();
                }
            }
            mapa.put(chave, new Entrada<>(valor, relogio.instant().plus(validade)));
        }
    }
}
