package com.priceintel.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;
import java.util.List;

@ConfigurationProperties("price-intel.marketplace")
public record MarketplaceProperties(Duration requestTimeout, int maxAttempts,
                                    String rapidApiKey, String rapidApiHost,
                                    int searchLimit, List<String> excludedRetailers) {
    public MarketplaceProperties {
        requestTimeout = requestTimeout == null ? Duration.ofSeconds(8) : requestTimeout;
        maxAttempts = maxAttempts < 1 ? 3 : maxAttempts;
        rapidApiKey = rapidApiKey == null ? "" : rapidApiKey.trim();
        rapidApiHost = rapidApiHost == null ? "" : rapidApiHost.trim();
        searchLimit = searchLimit < 1 ? 20 : Math.min(searchLimit, 100);
        excludedRetailers = excludedRetailers == null ? List.of() : List.copyOf(excludedRetailers);
    }
}
