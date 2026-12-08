package br.com.performacloud.platform.core.contratos.internal.dominio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Modelo de documento (contrato padrão da Performa) em HTML com variáveis Handlebars. O jurídico edita um rascunho e
 * publica: cada publicação vira uma {@link VersaoDoModelo} imutável.
 */
public final class Modelo {

    static final int TAMANHO_MAXIMO_DO_CORPO = 500_000;

    private final UUID id;
    private String nome;
    private String descricao;
    private String rascunho;
    private final List<VersaoDoModelo> versoes = new ArrayList<>();
    private final Instant criadoEm;
    private final String criadoPor;
    private Instant atualizadoEm;
    private String atualizadoPor;
    private final long versao;

    private Modelo(UUID id, Instant criadoEm, String criadoPor, long versao) {
        this.id = Objects.requireNonNull(id);
        this.criadoEm = criadoEm;
        this.criadoPor = criadoPor;
        this.versao = versao;
    }

    public static Modelo novo(UUID id, String nome, String descricao, String corpo, String usuario, Instant agora) {
        Modelo m = new Modelo(id, agora, usuario, 0);
        m.editar(nome, descricao, corpo, usuario, agora);
        return m;
    }

    public static Modelo reconstituir(UUID id, String nome, String descricao, String rascunho,
                                      List<VersaoDoModelo> versoes, Instant criadoEm, String criadoPor,
                                      Instant atualizadoEm, String atualizadoPor, long versao) {
        Modelo m = new Modelo(id, criadoEm, criadoPor, versao);
        m.nome = nome;
        m.descricao = descricao;
        m.rascunho = rascunho;
        m.versoes.addAll(versoes);
        m.versoes.sort(Comparator.comparingInt(VersaoDoModelo::numero));
        m.atualizadoEm = atualizadoEm;
        m.atualizadoPor = atualizadoPor;
        return m;
    }

    /** Muda nome, descrição e o rascunho. Contratos já gerados não mudam: usam versões publicadas. */
    public void editar(String nome, String descricao, String corpo, String usuario, Instant agora) {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException("Nome do modelo obrigatório");
        }
        if (corpo == null || corpo.isBlank()) {
            throw new IllegalArgumentException("O modelo não pode ficar vazio");
        }
        if (corpo.length() > TAMANHO_MAXIMO_DO_CORPO) {
            throw new IllegalArgumentException("Modelo grande demais");
        }
        this.nome = nome.trim();
        this.descricao = descricao == null || descricao.isBlank() ? null : descricao.trim();
        String atual = ultimaPublicada().map(VersaoDoModelo::corpo).orElse(null);
        // Igual ao publicado não é rascunho: não há o que publicar.
        this.rascunho = corpo.equals(atual) ? null : corpo;
        this.atualizadoEm = agora;
        this.atualizadoPor = usuario;
    }

    /**
     * Congela o rascunho como nova versão. Recusa variável fora do catálogo.
     *
     * @param referencias variáveis encontradas no corpo pelo motor de modelos
     */
    public VersaoDoModelo publicar(UUID versaoId, Set<String> referencias, String usuario, Instant agora) {
        if (rascunho == null) {
            throw new IllegalStateException("Não há alterações para publicar");
        }
        List<String> desconhecidas = CatalogoDeVariaveis.desconhecidas(referencias);
        if (!desconhecidas.isEmpty()) {
            throw new ModeloInvalidoException(desconhecidas.stream()
                    .map(v -> "Variável desconhecida: {{" + v + "}}")
                    .toList());
        }
        List<String> manuais = referencias.stream()
                .filter(CatalogoDeVariaveis::manual)
                .map(r -> r.substring(CatalogoDeVariaveis.PREFIXO_MANUAL.length()))
                .distinct()
                .sorted()
                .toList();
        int numero = ultimaPublicada().map(v -> v.numero() + 1).orElse(1);
        VersaoDoModelo v = new VersaoDoModelo(versaoId, id, numero, rascunho, referencias.stream().sorted().toList(),
                manuais, agora, usuario);
        versoes.add(v);
        rascunho = null;
        atualizadoEm = agora;
        atualizadoPor = usuario;
        return v;
    }

    public Optional<VersaoDoModelo> ultimaPublicada() {
        return versoes.isEmpty() ? Optional.empty() : Optional.of(versoes.get(versoes.size() - 1));
    }

    /** O que o editor mostra: o rascunho, ou a última versão publicada se não houver rascunho. */
    public String corpoEmEdicao() {
        return rascunho != null ? rascunho : ultimaPublicada().map(VersaoDoModelo::corpo).orElse("");
    }

    public UUID id() { return id; }
    public String nome() { return nome; }
    public String descricao() { return descricao; }
    public String rascunho() { return rascunho; }
    public boolean temRascunho() { return rascunho != null; }
    public List<VersaoDoModelo> versoes() { return List.copyOf(versoes); }
    public Instant criadoEm() { return criadoEm; }
    public String criadoPor() { return criadoPor; }
    public Instant atualizadoEm() { return atualizadoEm; }
    public String atualizadoPor() { return atualizadoPor; }
    public long versao() { return versao; }
}
