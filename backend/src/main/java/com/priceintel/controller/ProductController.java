package com.priceintel.controller;

import com.priceintel.api.ProductDtos.*;
import com.priceintel.service.ProductQueryService;
import com.priceintel.service.DealInsightService;
import com.priceintel.ingestion.RetailerIngestionService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductQueryService products;
    private final DealInsightService deals;
    private final RetailerIngestionService ingestion;
    public ProductController(ProductQueryService products, DealInsightService deals, RetailerIngestionService ingestion) {
        this.products = products;
        this.deals = deals;
        this.ingestion = ingestion;
    }

    @GetMapping("/search")
    @Operation(summary = "Search the catalog in a country market")
    public List<ProductSearchResult> search(
            @RequestParam @Size(min = 2, max = 100) String query,
            @RequestParam(defaultValue = "US") @Pattern(regexp = "[A-Za-z]{2}") String country) {
        requireUs(country);
        if (!ingestion.capabilities().liveDataConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Live product search is not configured. Add the subscribed RapidAPI host, endpoint, and provider response contract.");
        }
        var report = ingestion.discover(query, country);
        var results = products.search(query, country);
        if (results.isEmpty() && !report.failures().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Live marketplace search failed: " + report.failures().getFirst().message());
        }
        return results;
    }

    @GetMapping("/markets")
    @Operation(summary = "List markets and live data sources configured for this deployment")
    public RetailerIngestionService.MarketCapabilities markets() { return ingestion.capabilities(); }

    @GetMapping("/{id}/recommendations")
    @Operation(summary = "Rank offers and explain every score")
    public RecommendationResponse recommendations(@PathVariable Long id,
            @RequestParam(defaultValue = "US") @Pattern(regexp = "[A-Za-z]{2}") String country) {
        requireUs(country);
        ingestion.discoverProductOffers(id, country);
        return products.recommendations(id, country);
    }

    @GetMapping("/{productId}/offers/{offerId}/price-history")
    @Operation(summary = "Return time-series price history for an offer")
    public PriceHistoryResponse priceHistory(@PathVariable Long productId, @PathVariable Long offerId,
            @RequestParam(defaultValue = "30") @Min(1) @Max(365) int days) {
        return products.priceHistory(productId, offerId, days);
    }

    @GetMapping("/{productId}/offers/{offerId}/deal-insight")
    @Operation(summary = "Evaluate whether the current offer is a true deal")
    public DealInsightResponse dealInsight(@PathVariable Long productId, @PathVariable Long offerId,
            @RequestParam(defaultValue = "90") @Min(7) @Max(365) int days) {
        return deals.insight(productId, offerId, days);
    }

    private void requireUs(String country) {
        if (!"US".equalsIgnoreCase(country)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "MarketLens currently supports the US market only.");
        }
    }
}
