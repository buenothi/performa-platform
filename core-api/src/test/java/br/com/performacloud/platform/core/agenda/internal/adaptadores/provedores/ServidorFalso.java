package br.com.performacloud.platform.core.agenda.internal.adaptadores.provedores;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Servidor HTTP local que imita um provedor de agenda nos testes. Guarda o que recebeu para conferir depois. */
public final class ServidorFalso implements AutoCloseable {

    /** O que chegou: caminho, query, cabeçalhos e formulário do corpo. */
    public record Pedido(String caminho, String query, Map<String, String> cabecalhos, Map<String, String> formulario) {
    }

    public record Resposta(int status, String corpo) {
    }

    private final HttpServer servidor;
    public final List<Pedido> pedidos = new ArrayList<>();

    public ServidorFalso() {
        try {
            servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        servidor.start();
    }

    public String base() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    public ServidorFalso rota(String caminho, Function<Pedido, Resposta> resposta) {
        servidor.createContext(caminho, t -> responder(t, resposta));
        return this;
    }

    public synchronized List<Pedido> pedidosEm(String caminho) {
        return pedidos.stream().filter(p -> p.caminho().equals(caminho)).toList();
    }

    private void responder(HttpExchange t, Function<Pedido, Resposta> resposta) throws IOException {
        Map<String, String> cabecalhos = new LinkedHashMap<>();
        t.getRequestHeaders().forEach((k, v) -> cabecalhos.put(k.toLowerCase(), String.join(",", v)));
        String corpo = new String(t.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> formulario = new LinkedHashMap<>();
        if (!corpo.isBlank() && cabecalhos.getOrDefault("content-type", "").contains("form-urlencoded")) {
            for (String par : corpo.split("&")) {
                String[] kv = par.split("=", 2);
                formulario.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                        kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "");
            }
        }
        Pedido pedido = new Pedido(t.getRequestURI().getPath(), t.getRequestURI().getRawQuery(), cabecalhos, formulario);
        synchronized (this) {
            pedidos.add(pedido);
        }
        Resposta r = resposta.apply(pedido);
        byte[] bytes = r.corpo().getBytes(StandardCharsets.UTF_8);
        t.getResponseHeaders().add("Content-Type", "application/json");
        t.sendResponseHeaders(r.status(), bytes.length == 0 ? -1 : bytes.length);
        try (OutputStream out = t.getResponseBody()) {
            out.write(bytes);
        }
    }

    @Override
    public void close() {
        servidor.stop(0);
    }
}
