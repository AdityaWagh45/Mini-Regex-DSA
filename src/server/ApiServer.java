package server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import miniregex.Regex;
import miniregex.RegexSyntaxException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Tiny HTTP controller for the Mini-Regex engine.
 *
 * <p>The engine decides the match result. This adapter only:</p>
 * <ol>
 *   <li>reads a form-encoded request,</li>
 *   <li>calls {@link Regex#compile(String)} and {@link Regex#matches(String)},</li>
 *   <li>asks {@link NfaTrace} for a diagram/trace snapshot,</li>
 *   <li>writes a JSON response.</li>
 * </ol>
 *
 * <p>{@link NfaTrace} is a diagnostic observer over the public NFA API. It
 * never replaces {@link Regex#matches(String)} as the source of truth.</p>
 *
 * <p>Run after building:</p>
 * <pre>{@code java --add-modules jdk.httpserver -cp out server.ApiServer}</pre>
 */
public final class ApiServer {
    private static final int DEFAULT_PORT = 8080;

    private ApiServer() {
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_PORT;

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/health", ApiServer::handleHealth);
        server.createContext("/api/match", ApiServer::handleMatch);
        server.setExecutor(null);
        server.start();

        System.out.println("Mini-Regex API listening on http://localhost:" + port);
        System.out.println("POST /api/match   form fields: pattern, text");
        System.out.println("GET  /api/health");
    }

    private static void handleHealth(HttpExchange exchange) throws IOException {
        if (handlePreflight(exchange)) {
            return;
        }
        sendJson(exchange, 200, "{\"ok\":true}");
    }

    private static void handleMatch(HttpExchange exchange) throws IOException {
        if (handlePreflight(exchange)) {
            return;
        }

        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, errorJson("Use POST for /api/match", -1));
            return;
        }

        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> form = parseForm(body);
        String pattern = form.getOrDefault("pattern", "");
        String text = form.getOrDefault("text", "");

        try {
            Regex regex = Regex.compile(pattern);
            boolean matched = regex.matches(text);
            NfaTrace trace = new NfaTrace(regex.getNfa(), text, matched);
            String json = "{"
                    + "\"matched\":" + matched + ","
                    + "\"postfix\":" + Json.string(regex.getPostfixString()) + ","
                    + "\"pattern\":" + Json.string(pattern) + ","
                    + "\"text\":" + Json.string(text) + ","
                    + "\"error\":null,"
                    + "\"position\":-1,"
                    + "\"nfa\":" + trace.nfaJson() + ","
                    + "\"trace\":" + trace.traceJson()
                    + "}";
            sendJson(exchange, 200, json);
        } catch (RegexSyntaxException error) {
            String json = "{"
                    + "\"matched\":false,"
                    + "\"postfix\":null,"
                    + "\"pattern\":" + Json.string(pattern) + ","
                    + "\"text\":" + Json.string(text) + ","
                    + "\"error\":" + Json.string(cleanErrorMessage(error)) + ","
                    + "\"position\":" + error.getPosition() + ","
                    + "\"nfa\":null,"
                    + "\"trace\":null"
                    + "}";
            sendJson(exchange, 400, json);
        } catch (RuntimeException error) {
            sendJson(exchange, 500, errorJson("Internal error: " + error.getMessage(), -1));
        }
    }

    private static boolean handlePreflight(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");

        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return true;
        }
        return false;
    }

    private static Map<String, String> parseForm(String body) {
        Map<String, String> values = new HashMap<>();
        if (body == null || body.isEmpty()) {
            return values;
        }

        for (String pair : body.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int separator = pair.indexOf('=');
            String key = separator >= 0 ? pair.substring(0, separator) : pair;
            String value = separator >= 0 ? pair.substring(separator + 1) : "";
            values.put(
                    URLDecoder.decode(key, StandardCharsets.UTF_8),
                    URLDecoder.decode(value, StandardCharsets.UTF_8));
        }
        return values;
    }

    /**
     * Keeps the API response clean: the position is already a separate field.
     * RegexSyntaxException appends " (position N)" to its message.
     */
    private static String cleanErrorMessage(RegexSyntaxException error) {
        String message = error.getMessage();
        if (message == null || message.isEmpty()) {
            return "Syntax error";
        }
        int suffix = message.lastIndexOf(" (position ");
        if (suffix > 0 && message.endsWith(")")) {
            return message.substring(0, suffix);
        }
        return message;
    }

    private static String errorJson(String message, int position) {
        return "{"
                + "\"matched\":false,"
                + "\"postfix\":null,"
                + "\"error\":" + Json.string(message) + ","
                + "\"position\":" + position + ","
                + "\"nfa\":null,"
                + "\"trace\":null,"
                + "\"pattern\":null,"
                + "\"text\":null"
                + "}";
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream body = exchange.getResponseBody()) {
            body.write(bytes);
        }
    }
}
