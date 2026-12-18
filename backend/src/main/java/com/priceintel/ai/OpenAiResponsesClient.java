package com.priceintel.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.priceintel.config.AiProperties;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.util.*;

@Component
public class OpenAiResponsesClient implements AiProviderClient {
    private final AiProperties properties;
    private final RestClient client;

    public OpenAiResponsesClient(AiProperties properties) {
        this.properties = properties;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout()).build());
        factory.setReadTimeout(properties.requestTimeout());
        this.client = RestClient.builder().baseUrl("https://api.openai.com/v1")
                .requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + properties.openaiApiKey())
                .build();
    }

    @Override public String name() { return "OpenAI"; }
    @Override public boolean configured() { return !properties.openaiApiKey().isBlank(); }

    @Override
    public AiResult generate(String instructions, String prompt) {
        Map<String, Object> webSearch = new LinkedHashMap<>();
        webSearch.put("type", "web_search");
        webSearch.put("external_web_access", true);
        webSearch.put("search_context_size", "medium");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.openaiModel());
        body.put("instructions", instructions);
        body.put("input", prompt);
        body.put("tools", List.of(webSearch));
        body.put("tool_choice", "auto");
        body.put("max_tool_calls", 4);
        body.put("max_output_tokens", 1400);
        body.put("reasoning", Map.of("effort", "low"));
        body.put("include", List.of("web_search_call.action.sources"));

        JsonNode response = client.post().uri("/responses").body(body).retrieve().body(JsonNode.class);
        if (response == null) throw new IllegalStateException("OpenAI returned an empty response");
        String text = outputText(response);
        if (text.isBlank()) throw new IllegalStateException("OpenAI returned no assistant text");
        return new AiResult(text, sources(response), name(), properties.openaiModel());
    }

    private String outputText(JsonNode response) {
        List<String> parts = new ArrayList<>();
        for (JsonNode item : response.path("output")) {
            for (JsonNode content : item.path("content")) {
                if ("output_text".equals(content.path("type").asText()) && content.path("text").isTextual()) {
                    parts.add(content.path("text").asText());
                }
            }
        }
        return String.join("\n\n", parts).trim();
    }

    private List<Source> sources(JsonNode response) {
        Map<String, Source> unique = new LinkedHashMap<>();
        response.path("output").forEach(item -> {
            item.path("content").forEach(content -> content.path("annotations").forEach(annotation -> {
                JsonNode citation = annotation.has("url_citation") ? annotation.path("url_citation") : annotation;
                addSource(unique, citation.path("title").asText("Source"), citation.path("url").asText());
            }));
            item.path("action").path("sources").forEach(source ->
                    addSource(unique, source.path("title").asText("Source"), source.path("url").asText()));
        });
        return unique.values().stream().limit(12).toList();
    }

    private void addSource(Map<String, Source> sources, String title, String url) {
        if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
            sources.putIfAbsent(url, new Source(title.isBlank() ? "Source" : title, url));
        }
    }
}
