package br.com.performacloud.platform.core;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import com.sun.net.httpserver.HttpServer;

/**
 * Servidor HTTP mínimo para testar adaptadores (S3, Google Drive, Dropbox) sem rede nem Docker. Guarda as
 * requisições e responde com o que a função devolver.
 */
public final class ServidorHttpFalso implements AutoCloseable {

    public record Requisicao(String metodo, String caminho, String query, Map<String, List<String>> cabecalhos, byte[] corpo) {

        public String cabecalho(String nome) {
            return cabecalhos.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(nome))
                    .map(e -> e.getValue().get(0)).findFirst().orElse(null);
        }

        public String texto() {
            return new String(corpo, StandardCharsets.UTF_8);
        }
    }

    public record Resposta(int status, Map<String, String> cabecalhos, byte[] corpo) {

        public static Resposta json(String json) {
            return new Resposta(200, Map.of("Content-Type", "application/json"), json.getBytes(StandardCharsets.UTF_8));
        }

        public static Resposta bytes(byte[] corpo) {
            return new Resposta(200, Map.of("Content-Type", "application/octet-stream"), corpo);
        }

        public static Resposta status(int status) {
            return new Resposta(status, Map.of(), new byte[0]);
        }

        public static Resposta erro(int status, String json) {
            return new Resposta(status, Map.of("Content-Type", "application/json"), json.getBytes(StandardCharsets.UTF_8));
        }
    }

    private final HttpServer servidor;
    public final List<Requisicao> requisicoes = new CopyOnWriteArrayList<>();
    private volatile Function<Requisicao, Resposta> tratar;

    public ServidorHttpFalso(Function<Requisicao, Resposta> tratar) throws IOException {
        this.tratar = tratar;
        this.servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", troca -> {
            try (troca) {
                Requisicao r = new Requisicao(troca.getRequestMethod(), troca.getRequestURI().getPath(),
                        troca.getRequestURI().getRawQuery(), Map.copyOf(troca.getRequestHeaders()),
                        troca.getRequestBody().readAllBytes());
                requisicoes.add(r);
                Resposta resp;
                try {
                    resp = this.tratar.apply(r);
                } catch (RuntimeException e) {
                    resp = new Resposta(500, Map.of(), String.valueOf(e).getBytes(StandardCharsets.UTF_8));
                }
                resp.cabecalhos().forEach((k, v) -> troca.getResponseHeaders().add(k, v));
                boolean semCorpo = resp.corpo().length == 0 || "HEAD".equals(r.metodo());
                troca.sendResponseHeaders(resp.status(), semCorpo ? -1 : resp.corpo().length);
                if (!semCorpo) {
                    troca.getResponseBody().write(resp.corpo());
                }
            }
        });
        servidor.start();
    }

    public void trocar(Function<Requisicao, Resposta> tratar) {
        this.tratar = tratar;
    }

    public String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    @Override
    public void close() {
        servidor.stop(0);
    }
}
