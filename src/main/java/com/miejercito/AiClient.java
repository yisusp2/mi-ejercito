package com.miejercito;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;

/** Conexion opcional con un modelo de IA (Ollama en tu PC, Anthropic o compatible con OpenAI). */
final class AiClient {
    private AiClient() {}

    record Message(String role, String content) {}

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /** Se vuelve a leer en cada conversacion, asi no hace falta reiniciar. */
    static Properties config() {
        Properties p = new Properties();
        Path file = FMLPaths.CONFIGDIR.get().resolve("miejercito-ia.properties");
        try {
            if (!Files.exists(file)) {
                try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                    out.write("# proveedor: ninguno, ollama, anthropic u openai\n"
                            + "proveedor=ninguno\n"
                            + "# Ollama: llama3.1   Anthropic: claude-haiku-5-5\n"
                            + "modelo=llama3.1\n"
                            + "# Solo si usas otro servidor\n"
                            + "url=\n"
                            + "# Clave de API (anthropic u openai). No compartas este archivo.\n"
                            + "clave=\n");
                }
            }
            try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(in);
            }
        } catch (IOException e) {
            LogUtils.getLogger().warn("No se pudo leer la configuracion de IA", e);
        }
        return p;
    }

    static boolean enabled(Properties config) {
        return !config.getProperty("proveedor", "ninguno").trim().equalsIgnoreCase("ninguno");
    }

    static CompletableFuture<String> ask(Properties config, String system, List<Message> history) {
        String provider = config.getProperty("proveedor", "").trim().toLowerCase();
        String key = config.getProperty("clave", "").trim();
        String url = config.getProperty("url", "").trim();
        if (url.isEmpty()) {
            url = switch (provider) {
                case "anthropic" -> "https://api.anthropic.com";
                case "openai" -> "https://api.openai.com";
                default -> "http://localhost:11434";
            };
        }
        JsonObject body = new JsonObject();
        body.addProperty("model", config.getProperty("modelo", "llama3.1").trim());
        JsonArray messages = new JsonArray();
        if (!provider.equals("anthropic")) messages.add(message("system", system));
        history.forEach(m -> messages.add(message(m.role(), m.content())));
        body.add("messages", messages);
        String path;
        if (provider.equals("anthropic")) {
            body.addProperty("system", system);
            body.addProperty("max_tokens", 300);
            path = "/v1/messages";
        } else if (provider.equals("openai")) {
            path = "/v1/chat/completions";
        } else {
            body.addProperty("stream", false);
            path = "/api/chat";
        }
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url + path))
                    .timeout(Duration.ofSeconds(60))
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(new Gson().toJson(body), StandardCharsets.UTF_8));
            if (provider.equals("anthropic")) {
                request.header("x-api-key", key).header("anthropic-version", "2023-06-01");
            } else if (provider.equals("openai")) {
                request.header("authorization", "Bearer " + key);
            }
            return HTTP.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenApply(response -> parse(provider, response));
        } catch (IllegalArgumentException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    private static JsonObject message(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }

    private static String parse(String provider, HttpResponse<String> response) {
        if (response.statusCode() != 200) {
            throw new IllegalStateException("HTTP " + response.statusCode() + ": " + response.body());
        }
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        return switch (provider) {
            case "anthropic" -> json.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString();
            case "openai" -> json.getAsJsonArray("choices").get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content").getAsString();
            default -> json.getAsJsonObject("message").get("content").getAsString();
        };
    }
}
