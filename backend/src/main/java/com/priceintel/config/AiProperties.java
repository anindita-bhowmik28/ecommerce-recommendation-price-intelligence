package com.priceintel.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;

@ConfigurationProperties("price-intel.ai")
public record AiProperties(String openaiApiKey, String openaiModel,
                           String geminiApiKey, String geminiModel,
                           Duration requestTimeout, int historyLimit) {
    public AiProperties {
        openaiApiKey = openaiApiKey == null ? "" : openaiApiKey;
        openaiModel = openaiModel == null || openaiModel.isBlank() ? "gpt-6.3-astra" : openaiModel;
        geminiApiKey = geminiApiKey == null ? "" : geminiApiKey;
        geminiModel = geminiModel == null || geminiModel.isBlank() ? "gemini-3.1-flash-lite" : geminiModel;
        requestTimeout = requestTimeout == null ? Duration.ofSeconds(45) : requestTimeout;
        historyLimit = historyLimit < 2 ? 12 : Math.min(historyLimit, 30);
    }
}
