package br.com.performacloud.platform.core.arquivos.internal.aplicacao;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.com.performacloud.platform.core.arquivos.Arquivos;
import br.com.performacloud.platform.core.arquivos.internal.dominio.CaminhoLegivel;
import br.com.performacloud.platform.core.arquivos.internal.dominio.ConfiguracaoDoArmazenamento;
import br.com.performacloud.platform.core.arquivos.internal.dominio.ConfiguracaoRepositorio;
import br.com.performacloud.platform.core.arquivos.internal.dominio.Destino;
import br.com.performacloud.platform.core.arquivos.internal.dominio.DestinoIndisponivelException;
import br.com.performacloud.platform.core.arquivos.internal.dominio.RegistroDoArquivo;
import br.com.performacloud.platform.core.arquivos.internal.dominio.RegistroRepositorio;
import br.com.performacloud.platform.core.shared.TenantContext;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Guarda e lê arquivos no destino certo, troca o destino e move arquivos entre destinos. */
@Service
@Transactional
public class ArquivosService implements Arquivos {

    private static final Logger LOG = LoggerFactory.getLogger(ArquivosService.class);

    private final RegistroRepositorio registros;
    private final ConfiguracaoRepositorio configuracoes;
    private final Map<Destino, Armazenamento> armazenamentos = new EnumMap<>(Destino.class);
    private final CredenciaisDosDestinos credenciais;
    private final Clock clock;

    ArquivosService(RegistroRepositorio registros, ConfiguracaoRepositorio configuracoes, List<Armazenamento> armazenamentos,
                    CredenciaisDosDestinos credenciais, Clock clock) {
        this.registros = registros;
        this.configuracoes = configuracoes;
        armazenamentos.forEach(a -> this.armazenamentos.put(a.destino(), a));
        this.credenciais = credenciais;
        this.clock = clock;
    }

    @Override
    public void guardar(UUID tenantId, String chave, String caminhoLegivel, String tipoDeConteudo, byte[] conteudo) {
        List<String> caminho = CaminhoLegivel.partes(caminhoLegivel, chave);
        Armazenamento.Conteudo arquivo = new Armazenamento.Conteudo(tenantId, chave, caminho, tipoDeConteudo, conteudo);
        Destino alvo = configuracao().destino();
        Destino usado = alvo;
        String referencia;
        try {
            referencia = gravar(alvo, arquivo);
        } catch (RuntimeException e) {
            if (alvo == Destino.BANCO) {
                throw e;
            }
            // O arquivo não pode se perder porque o Drive caiu: vai para o banco e a migração leva depois.
            LOG.warn("Não deu para guardar {} em {} ({}); ficou no banco até a próxima migração", chave, alvo.nome(),
                    e.getMessage());
            usado = Destino.BANCO;
            referencia = gravar(Destino.BANCO, arquivo);
        }
        registros.inserir(new RegistroDoArquivo(chave, tenantId, tipoDeConteudo, conteudo.length, sha256(conteudo),
                String.join("/", caminho), usado, referencia, clock.instant(), null));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<byte[]> ler(String chave) {
        return registros.buscar(chave).map(this::lerConteudo);
    }

    /** Conteúdo de um arquivo do índice, conferido pelo hash. */
    @Transactional(readOnly = true)
    public byte[] lerConteudo(RegistroDoArquivo r) {
        Map<String, String> cred = credenciaisOuErro(r.destino());
        byte[] bytes = usando(r.destino(), () -> armazenamento(r.destino()).ler(r.referencia(), cred));
        if (!sha256(bytes).equals(r.sha256())) {
            throw new DestinoIndisponivelException("O arquivo " + r.chave() + " em " + r.destino().nome()
                    + " não confere com o original (hash diferente)");
        }
        return bytes;
    }

    @Transactional(readOnly = true)
    public ConfiguracaoDoArmazenamento configuracao() {
        return configuracoes.buscar().orElseGet(ConfiguracaoDoArmazenamento::padrao);
    }

    /** Destinos com as credenciais ligadas em Configurações &gt; Integrações (o banco está sempre disponível). */
    @Transactional(readOnly = true)
    public Map<Destino, Boolean> disponiveis() {
        Map<Destino, Boolean> m = new EnumMap<>(Destino.class);
        Arrays.stream(Destino.values()).forEach(d -> m.put(d, credenciais.de(d).isPresent()));
        return m;
    }

    @Transactional(readOnly = true)
    public Map<Destino, Long> contarPorDestino() {
        Map<Destino, Long> m = new EnumMap<>(Destino.class);
        Arrays.stream(Destino.values()).forEach(d -> m.put(d, 0L));
        m.putAll(registros.contarPorDestino());
        return m;
    }

    /** Troca o destino dos arquivos novos. Antes, testa o destino: não adianta escolher um que não grava. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ConfiguracaoDoArmazenamento alterarDestino(Destino novo, long versaoEsperada) {
        ConfiguracaoDoArmazenamento atual = configuracao();
        if (atual.versao() != versaoEsperada) {
            throw new VersaoDesatualizadaException("Armazenamento", null);
        }
        if (novo != Destino.BANCO) {
            testar(novo);
        }
        return configuracoes.salvar(new ConfiguracaoDoArmazenamento(novo, atual.versao(), clock.instant(),
                TenantContext.exigir().usuarioId()));
    }

    /** Grava um arquivinho de teste, lê de volta e apaga. Lança {@link DestinoIndisponivelException} com o motivo. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void testar(Destino destino) {
        Map<String, String> cred = credenciaisOuErro(destino);
        byte[] bytes = ("Teste de conexão da Performa em " + clock.instant() + ". Pode apagar.")
                .getBytes(StandardCharsets.UTF_8);
        String nome = "teste-de-conexao-" + UUID.randomUUID().toString().substring(0, 8) + ".txt";
        Armazenamento.Conteudo teste = new Armazenamento.Conteudo(new UUID(0, 0), "teste/" + nome,
                List.of("Teste de conexão", nome), "text/plain", bytes);
        Armazenamento a = armazenamento(destino);
        String ref = usando(destino, () -> a.gravar(teste, cred));
        byte[] lido = usando(destino, () -> a.ler(ref, cred));
        usando(destino, () -> {
            a.apagar(ref, cred);
            return null;
        });
        if (!Arrays.equals(bytes, lido)) {
            throw new DestinoIndisponivelException(destino.nome() + " gravou o arquivo de teste, mas devolveu outro conteúdo");
        }
    }

    // --- Migração (chamada pela MigracaoDeArquivos, um arquivo por vez) ---

    @Transactional(readOnly = true)
    public List<RegistroDoArquivo> foraDe(Destino destino, Collection<String> pular, int limite) {
        return registros.foraDe(destino, pular, limite);
    }

    /** Grava a cópia no destino novo e confere lendo de volta. Devolve a referência nova. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public String copiarConferindo(RegistroDoArquivo r, byte[] bytes, Destino alvo) {
        Map<String, String> cred = credenciaisOuErro(alvo);
        Armazenamento a = armazenamento(alvo);
        Armazenamento.Conteudo c = new Armazenamento.Conteudo(r.tenantId(), r.chave(),
                CaminhoLegivel.partes(r.caminhoLegivel(), r.chave()), r.tipoDeConteudo(), bytes);
        String ref = usando(alvo, () -> a.gravar(c, cred));
        byte[] lido = usando(alvo, () -> a.ler(ref, cred));
        if (!sha256(lido).equals(r.sha256())) {
            throw new DestinoIndisponivelException("A cópia em " + alvo.nome() + " não confere com o original");
        }
        return ref;
    }

    public void registrarMudanca(RegistroDoArquivo r, Destino alvo, String referencia) {
        registros.atualizar(r.movidoPara(alvo, referencia, clock.instant()));
    }

    /** Depois de copiado e conferido, apaga da origem. Se falhar, só fica uma cópia sobrando. */
    public void apagarDaOrigem(RegistroDoArquivo origem) {
        try {
            Map<String, String> cred = credenciaisOuErro(origem.destino());
            armazenamento(origem.destino()).apagar(origem.referencia(), cred);
        } catch (RuntimeException e) {
            LOG.warn("{} foi movido, mas a cópia antiga em {} não foi apagada: {}", origem.chave(),
                    origem.destino().nome(), e.getMessage());
        }
    }

    private String gravar(Destino destino, Armazenamento.Conteudo arquivo) {
        Map<String, String> cred = credenciaisOuErro(destino);
        return usando(destino, () -> armazenamento(destino).gravar(arquivo, cred));
    }

    private Map<String, String> credenciaisOuErro(Destino destino) {
        return credenciais.de(destino).orElseThrow(() -> new DestinoIndisponivelException("A integração " + destino.nome()
                + " está desligada ou sem credenciais. Ligue em Configurações > Integrações."));
    }

    private Armazenamento armazenamento(Destino destino) {
        Armazenamento a = armazenamentos.get(destino);
        if (a == null) {
            throw new DestinoIndisponivelException("Destino sem adaptador: " + destino);
        }
        return a;
    }

    /** Erros dos adaptadores viram uma mensagem que a pessoa entende, com o nome do destino. */
    private static <T> T usando(Destino destino, java.util.function.Supplier<T> acao) {
        try {
            return acao.get();
        } catch (DestinoIndisponivelException e) {
            throw e;
        } catch (RuntimeException e) {
            if (destino == Destino.BANCO) {
                throw e;
            }
            String motivo = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            throw new DestinoIndisponivelException(destino.nome() + ": " + limitar(motivo), e);
        }
    }

    private static String limitar(String s) {
        String uma = s.replaceAll("\\s+", " ").strip();
        return uma.length() > 300 ? uma.substring(0, 300) + "…" : uma;
    }

    static String sha256(byte[] conteudo) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
