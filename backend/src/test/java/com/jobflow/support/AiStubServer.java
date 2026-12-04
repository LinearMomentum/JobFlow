package com.jobflow.support;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * 本地 OpenAI 兼容 Chat Completions stub，用于集成测试。
 */
public final class AiStubServer implements AutoCloseable {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final HttpServer server;
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicReference<String> content = new AtomicReference<>("stub result");
    private final AtomicReference<String> lastRequestBody = new AtomicReference<>("");
    private final AtomicReference<String> lastAuthorization = new AtomicReference<>();

    private AiStubServer(HttpServer server) {
        this.server = server;
    }

    public static AiStubServer start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AiStubServer stub = new AiStubServer(server);
        server.createContext("/v1/chat/completions", stub::handle);
        server.start();
        return stub;
    }

    public String endpoint() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    public void setStatus(int value) {
        status.set(value);
    }

    public void setContent(String value) {
        content.set(value);
    }

    public String lastRequestBody() {
        return lastRequestBody.get();
    }

    public String lastAuthorization() {
        return lastAuthorization.get();
    }

    public void reset() {
        status.set(200);
        content.set("stub result");
        lastRequestBody.set("");
        lastAuthorization.set(null);
    }

    private void handle(HttpExchange exchange) throws IOException {
        lastRequestBody.set(new String(exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8));
        lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        int responseStatus = status.get();
        String body;
        if (responseStatus == 200) {
            ObjectNode root = MAPPER.createObjectNode();
            ArrayNode choices = root.putArray("choices");
            ObjectNode choice = choices.addObject();
            choice.put("index", 0);
            choice.putObject("message")
                    .put("role", "assistant")
                    .put("content", content.get());
            body = root.toString();
        }
        else {
            ObjectNode root = MAPPER.createObjectNode();
            root.putObject("error").put("message", "stub failure");
            body = root.toString();
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(responseStatus, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
