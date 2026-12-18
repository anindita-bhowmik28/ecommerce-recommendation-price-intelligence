package com.priceintel.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.priceintel.config.MarketplaceProperties;
import com.priceintel.domain.Offer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class RapidApiProductSearchAdapter implements RetailerCatalogAdapter {
    private static final String SOURCE_NAME = "Google Shopping via RapidAPI";
    private static final Set<String> MARKETS = Set.of("US");
    private static final Map<String, String> CURRENCIES = Map.of("US", "USD");
    private static final Pattern MONEY = Pattern.compile("(?:\\$|USD\\s*)([0-9,]+(?:\\.[0-9]{1,2})?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HEADLINE_OFFER = Pattern.compile("headlineOfferDocid:([^,]+)");
    private static final Pattern RATING = Pattern.compile("([0-5](?:\\.[0-9])?)");

    private final MarketplaceProperties properties;
    private final RestClient client;

    @Autowired
    public RapidApiProductSearchAdapter(MarketplaceProperties properties) {
        this.properties = properties;
        this.client = configured() ? createClient(properties) : null;
    }

    RapidApiProductSearchAdapter(MarketplaceProperties properties, RestClient client) {
        this.properties = properties;
        this.client = client;
    }

    private static RestClient createClient(MarketplaceProperties properties) {
        var httpClient = HttpClient.newBuilder().connectTimeout(properties.requestTimeout()).build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.requestTimeout());
        return RestClient.builder().baseUrl("https://" + properties.rapidApiHost())
                .requestFactory(requestFactory)
                .defaultHeader("X-RapidAPI-Key", properties.rapidApiKey())
                .defaultHeader("X-RapidAPI-Host", properties.rapidApiHost())
                .build();
    }

    @Override public String retailerName() { return SOURCE_NAME; }

    @Override
    public boolean configured() {
        return !properties.rapidApiKey().isBlank() && !properties.rapidApiHost().isBlank();
    }

    @Override public Set<String> supportedMarkets() { return MARKETS; }

    @Override
    public boolean supportsMarket(String countryCode) {
        return countryCode != null && MARKETS.contains(countryCode.toUpperCase(Locale.ROOT));
    }

    @Override
    public RetailerOfferBatch search(String query, String countryCode) {
        if (!configured()) throw new IllegalStateException("RapidAPI product search is not configured");
        String market = countryCode.toUpperCase(Locale.ROOT);
        JsonNode response = executeSearch(query.trim(), market);
        if (!"OK".equalsIgnoreCase(response.path("status").asText())) {
            String message = response.path("error").path("message").asText("RapidAPI returned an error");
            throw new IllegalStateException(message);
        }

        Instant observedAt = Instant.now();
        List<ExternalOffer> offers = new ArrayList<>();
        for (JsonNode product : response.path("data").path("products")) {
            toOffer(product, market, observedAt).ifPresent(offers::add);
        }
        return new RetailerOfferBatch(SOURCE_NAME, observedAt, false, offers);
    }

    private JsonNode executeSearch(String query, String market) {
        RestClientException last = null;
        for (int attempt = 1; attempt <= properties.maxAttempts(); attempt++) {
            try {
                return client.get().uri(uri -> uri.path("/search")
                                .queryParam("q", query)
                                .queryParam("country", market.toLowerCase(Locale.ROOT))
                                .queryParam("language", "en")
                                .queryParam("limit", properties.searchLimit()).build())
                        .retrieve().body(JsonNode.class);
            } catch (RestClientResponseException exception) {
                if (exception.getStatusCode().is4xxClientError()) throw exception;
                last = exception;
            } catch (RestClientException exception) {
                last = exception;
            }
        }
        throw new IllegalStateException("RapidAPI product search failed after retries", last);
    }

    @Override
    public java.util.Optional<RetailerOfferBatch> productOffers(String providerProductId, String countryCode) {
        if (!configured() || providerProductId == null || providerProductId.isBlank() || !supportsMarket(countryCode)) {
            return java.util.Optional.empty();
        }
        String market = countryCode.toUpperCase(Locale.ROOT);
        JsonNode response = executeProductOffers(providerProductId, market);
        if (!"OK".equalsIgnoreCase(response.path("status").asText())) {
            throw new IllegalStateException(response.path("error").path("message")
                    .asText("RapidAPI product offers returned an error"));
        }
        JsonNode data = response.path("data");
        Instant observedAt = Instant.now();
        List<ExternalOffer> offers = new ArrayList<>();
        for (JsonNode offer : data.path("offers")) {
            toDetailedOffer(data, offer, market, observedAt).ifPresent(offers::add);
        }
        return java.util.Optional.of(new RetailerOfferBatch(SOURCE_NAME, observedAt, false, offers));
    }

    private JsonNode executeProductOffers(String providerProductId, String market) {
        RestClientException last = null;
        for (int attempt = 1; attempt <= properties.maxAttempts(); attempt++) {
            try {
                return client.get().uri(uri -> uri.path("/product-offers")
                                .queryParam("product_id", providerProductId)
                                .queryParam("country", market.toLowerCase(Locale.ROOT))
                                .queryParam("language", "en").build())
                        .retrieve().body(JsonNode.class);
            } catch (RestClientResponseException exception) {
                if (exception.getStatusCode().is4xxClientError()) throw exception;
                last = exception;
            } catch (RestClientException exception) {
                last = exception;
            }
        }
        throw new IllegalStateException("RapidAPI product offers failed after retries", last);
    }

    private java.util.Optional<ExternalOffer> toDetailedOffer(JsonNode product, JsonNode offer,
                                                               String market, Instant observedAt) {
        String title = text(product, "product_title");
        String providerId = text(product, "product_id");
        String store = text(offer, "store_name");
        String offerId = text(offer, "offer_id");
        String url = text(offer, "offer_page_url");
        BigDecimal price = parseMoney(text(offer, "price"));
        if (title.isBlank() || providerId.isBlank() || store.isBlank() || offerId.isBlank()
                || url.isBlank() || price == null || excluded(store)) return java.util.Optional.empty();

        String shippingText = text(offer, "shipping");
        double rating = parseRating(text(offer, "store_rating"));
        long reviews = offer.path("store_review_count").asLong(0);
        String discount = text(offer, "percent_off");
        String badge = text(offer, "offer_badge");
        String condition = text(offer, "product_condition");
        String label = !discount.isBlank() ? discount : (!badge.isBlank() ? badge
                : (!shippingText.isBlank() ? shippingText : condition));
        String image = product.path("product_photos").isArray() && !product.path("product_photos").isEmpty()
                ? product.path("product_photos").get(0).asText(null) : null;
        String brand = text(product.path("product_attributes"), "Brand");
        if (brand.isBlank()) brand = inferBrand(title);

        return java.util.Optional.of(new ExternalOffer(title, brand, "Online marketplace", null, null,
                image, providerId, store, text(offer, "store_favicon"), stableId(store + "|" + offerId),
                market, price, CURRENCIES.getOrDefault(market, "USD"), parseShipping(shippingText),
                rating > 0 ? clamp((int) Math.round(rating * 20)) : 60,
                reviews > 0 ? clamp(40 + (int) Math.round(Math.log10(reviews + 1) * 12)) : 40,
                true, 0, label.isBlank() ? "Current offer" : label, url, observedAt));
    }

    private java.util.Optional<ExternalOffer> toOffer(JsonNode product, String market, Instant observedAt) {
        String title = text(product, "product_title");
        String providerId = text(product, "product_id");
        String store = text(product, "store_name");
        String url = text(product, "product_page_url");
        BigDecimal price = parseMoney(text(product, "price"));
        if (title.isBlank() || providerId.isBlank() || store.isBlank() || url.isBlank() || price == null
                || excluded(store)) return java.util.Optional.empty();

        String shippingText = text(product, "shipping");
        BigDecimal shipping = parseShipping(shippingText);
        double rating = product.path("product_rating").asDouble(0);
        long reviews = product.path("product_num_reviews").asLong(0);
        String discount = text(product, "discount_percent");
        String image = product.path("product_photos").isArray() && !product.path("product_photos").isEmpty()
                ? product.path("product_photos").get(0).asText(null) : null;
        int trust = rating > 0 ? clamp((int) Math.round(rating * 20)) : 60;
        int popularity = reviews > 0 ? clamp(40 + (int) Math.round(Math.log10(reviews + 1) * 12)) : 40;
        String label = !discount.isBlank() ? discount : (!shippingText.isBlank() ? shippingText : "Live marketplace offer");

        return java.util.Optional.of(new ExternalOffer(title, inferBrand(title), "Online marketplace",
                null, null, image, providerId, store, null, stableId(store + "|" + headlineOfferId(providerId)), market, price,
                CURRENCIES.getOrDefault(market, "USD"), shipping, trust, popularity, true, 0,
                label, url, observedAt));
    }

    private boolean excluded(String retailer) {
        String normalized = retailer.toLowerCase(Locale.ROOT);
        return properties.excludedRetailers().stream()
                .map(value -> value.toLowerCase(Locale.ROOT))
                .anyMatch(normalized::startsWith);
    }

    private BigDecimal parseShipping(String value) {
        if (value == null || value.isBlank() || value.toLowerCase(Locale.ROOT).contains("free")) return BigDecimal.ZERO;
        BigDecimal parsed = parseMoney(value);
        return parsed == null ? BigDecimal.ZERO : parsed;
    }

    private BigDecimal parseMoney(String value) {
        if (value == null) return null;
        var matcher = MONEY.matcher(value);
        if (!matcher.find()) return null;
        return new BigDecimal(matcher.group(1).replace(",", ""));
    }

    private String inferBrand(String title) {
        String first = title.strip().split("\\s+", 2)[0];
        return first.length() <= 40 ? first : "Unknown";
    }

    private double parseRating(String value) {
        if (value == null) return 0;
        var matcher = RATING.matcher(value);
        return matcher.find() ? Double.parseDouble(matcher.group(1)) : 0;
    }

    private String headlineOfferId(String providerProductId) {
        var matcher = HEADLINE_OFFER.matcher(providerProductId);
        return matcher.find() ? matcher.group(1) : providerProductId;
    }

    private String text(JsonNode node, String field) {
        return node.path(field).isTextual() ? node.path(field).asText().trim() : "";
    }

    private int clamp(int value) { return Math.max(0, Math.min(value, 100)); }

    private String stableId(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    @Override
    public RetailerOfferBatch refresh(List<Offer> knownOffers) {
        // Search results are refreshed on demand. Avoid spending a limited provider quota on idle polling.
        return new RetailerOfferBatch(SOURCE_NAME, Instant.now(), false, List.of());
    }
}
