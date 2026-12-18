package com.priceintel.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.priceintel.config.AiProperties;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class GeminiInteractionsClient implements AiProviderClient {
    private final AiProperties properties;
    private final RestClient client;

    public GeminiInteractionsClient(AiProperties properties) {
        this.properties = properties;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout()).build());
        factory.setReadTimeout(properties.requestTimeout());
        this.client = RestClient.builder().baseUrl("https://generativelanguage.googleapis.com/v1beta")
                .requestFactory(factory).defaultHeader("x-goog-api-key", properties.geminiApiKey()).build();
    }

    @Override public String name() { return "Gemini fallback"; }
    @Override public boolean configured() { return !properties.geminiApiKey().isBlank(); }

    @Override
    public AiResult generate(String instructions, String prompt) {
        JsonNode response = client.post().uri("/interactions")
                .body(Map.of("model", properties.geminiModel(), "input", instructions + "\n\n" + prompt))
                .retrieve().body(JsonNode.class);
        if (response == null) throw new IllegalStateException("Gemini returned an empty response");
        List<String> parts = new ArrayList<>();
        response.path("steps").forEach(step -> {
            if ("model_output".equals(step.path("type").asText())) {
                step.path("content").forEach(content -> {
                    if (content.path("text").isTextual()) parts.add(content.path("text").asText());
                });
            }
        });
        String text = String.join("\n\n", parts).trim();
        if (text.isBlank()) throw new IllegalStateException("Gemini returned no assistant text");
        return new AiResult(text, List.of(), name(), properties.geminiModel());
    }
}
