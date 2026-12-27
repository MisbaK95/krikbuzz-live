package com.krikbuzz.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Optional dependency: every failure returns empty so callers use their fallback. */
@Component
public class GeminiClient {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper json = new ObjectMapper();
    private final String key, model;
    // back-off per kind of request, so a commentary rate limit does not switch moderation off
    private final Map<String, Long> pausedUntil = new java.util.concurrent.ConcurrentHashMap<>();

    public GeminiClient(@Value("${app.gemini.key}") String key, @Value("${app.gemini.model}") String model) {
        this.key = key.trim(); this.model = model.trim().toLowerCase().replace(' ', '-');
    }

    public Optional<String> generate(String system, String user) {
        if (key.isBlank() || System.currentTimeMillis() < pausedUntil.getOrDefault(system, 0L)) return Optional.empty();
        try {
            var body = Map.of(
                    "systemInstruction", Map.of("parts", List.of(Map.of("text", system))),
                    "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", user)))),
                    "generationConfig", Map.of("maxOutputTokens", 512));
            var request = HttpRequest.newBuilder(URI.create(
                            "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent"))
                    .timeout(Duration.ofSeconds(4)).header("x-goog-api-key", key).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                int status = response.statusCode();
                // quota: wait a minute; bad key or model: retrying soon cannot help
                long pause = status == 429 ? 60_000 : status >= 500 ? 10_000 : 300_000;
                pausedUntil.put(system, System.currentTimeMillis() + pause);
                String hint = status == 429 ? "quota or rate limit reached" : status == 404 ? "check GEMINI_MODEL"
                        : status >= 500 ? "service unavailable" : "check GEMINI_API_KEY and GEMINI_MODEL";
                LoggerFactory.getLogger(getClass()).warn("Gemini returned HTTP {} ({}); using fallback", status, hint);
                return Optional.empty();
            }
            String text = json.readTree(response.body()).at("/candidates/0/content/parts/0/text").asText("").strip();
            return text.isEmpty() ? Optional.empty() : Optional.of(text);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception e) {
            LoggerFactory.getLogger(getClass()).warn("Gemini call failed: {}", e.toString());
            return Optional.empty();
        }
    }
}
