package com.priceintel.ingestion;

import io.micrometer.core.instrument.MeterRegistry;
import com.priceintel.service.AlertEvaluationService;
import com.priceintel.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class RetailerIngestionService {
    private static final Logger log = LoggerFactory.getLogger(RetailerIngestionService.class);
    private final List<RetailerCatalogAdapter> adapters;
    private final OfferImportService importer;
    private final MeterRegistry metrics;
    private final AlertEvaluationService alertEvaluation;
    private final ProductRepository products;

    public RetailerIngestionService(List<RetailerCatalogAdapter> adapters,
                                    OfferImportService importer, MeterRegistry metrics,
                                    AlertEvaluationService alertEvaluation, ProductRepository products) {
        this.adapters = adapters;
        this.importer = importer;
        this.metrics = metrics;
        this.alertEvaluation = alertEvaluation;
        this.products = products;
    }

    @CacheEvict(cacheNames = {"product-search", "recommendations", "deal-insights"}, allEntries = true)
    public IngestionReport discover(String query, String countryCode) {
        Instant startedAt = Instant.now();
        List<OfferImportService.ImportResult> results = new ArrayList<>();
        List<AdapterFailure> failures = new ArrayList<>();
        for (RetailerCatalogAdapter adapter : adapters.stream()
                .filter(RetailerCatalogAdapter::configured)
                .filter(item -> item.supportsMarket(countryCode)).toList()) {
            try {
                results.add(importer.importBatch(adapter.search(query, countryCode)));
                metrics.counter("priceintel.discovery.success", "retailer", adapter.retailerName()).increment();
            } catch (RuntimeException exception) {
                log.error("Live catalog search failed for {}", adapter.retailerName(), exception);
                failures.add(new AdapterFailure(adapter.retailerName(), safeMessage(exception)));
                metrics.counter("priceintel.discovery.failure", "retailer", adapter.retailerName()).increment();
            }
        }
        return new IngestionReport(startedAt, Instant.now(), List.copyOf(results), List.copyOf(failures),
                new AlertEvaluationService.EvaluationReport(0, 0, Instant.now()));
    }

    public MarketCapabilities capabilities() {
        var configured = adapters.stream().filter(RetailerCatalogAdapter::configured).toList();
        var markets = configured.stream().flatMap(adapter -> adapter.supportedMarkets().stream()).distinct().sorted().toList();
        var sources = configured.stream().map(RetailerCatalogAdapter::retailerName).sorted().toList();
        return new MarketCapabilities(markets, sources, !configured.isEmpty());
    }

    @CacheEvict(cacheNames = {"product-search", "recommendations", "deal-insights"}, allEntries = true)
    public void discoverProductOffers(Long productId, String countryCode) {
        var product = products.findById(productId).orElse(null);
        if (product == null || product.getSourceProductId() == null || product.getSourceProductId().isBlank()) return;
        if (product.getOffersUpdatedAt() != null
                && product.getOffersUpdatedAt().isAfter(Instant.now().minus(java.time.Duration.ofMinutes(5)))) return;

        boolean imported = false;
        for (RetailerCatalogAdapter adapter : adapters.stream()
                .filter(RetailerCatalogAdapter::configured)
                .filter(item -> item.supportsMarket(countryCode)).toList()) {
            try {
                var batch = adapter.productOffers(product.getSourceProductId(), countryCode);
                if (batch.isPresent()) {
                    importer.importBatchForProduct(batch.get(), product);
                    imported = true;
                    metrics.counter("priceintel.product_offers.success", "retailer", adapter.retailerName()).increment();
                }
            } catch (RuntimeException exception) {
                log.error("Product offers lookup failed for {}", adapter.retailerName(), exception);
                metrics.counter("priceintel.product_offers.failure", "retailer", adapter.retailerName()).increment();
            }
        }
        if (imported) {
            product.setOffersUpdatedAt(Instant.now());
            products.save(product);
        }
    }

    @CacheEvict(cacheNames = {"product-search", "recommendations", "deal-insights"}, allEntries = true)
    public IngestionReport refreshAll() {
        Instant startedAt = Instant.now();
        List<OfferImportService.ImportResult> results = new ArrayList<>();
        List<AdapterFailure> failures = new ArrayList<>();
        for (RetailerCatalogAdapter adapter : adapters.stream().filter(RetailerCatalogAdapter::configured).toList()) {
            try {
                RetailerOfferBatch batch = adapter.refresh(offersFor(adapter));
                if (!adapter.retailerName().equalsIgnoreCase(batch.retailerName())) {
                    throw new IllegalStateException("Adapter and batch retailer names do not match");
                }
                var result = importer.importBatch(batch);
                results.add(result);
                metrics.counter("priceintel.ingestion.success", "retailer", adapter.retailerName()).increment();
            } catch (RuntimeException exception) {
                log.error("Retailer refresh failed for {}", adapter.retailerName(), exception);
                failures.add(new AdapterFailure(adapter.retailerName(), safeMessage(exception)));
                metrics.counter("priceintel.ingestion.failure", "retailer", adapter.retailerName()).increment();
            }
        }
        var alerts = alertEvaluation.evaluateActiveAlerts();
        return new IngestionReport(startedAt, Instant.now(), List.copyOf(results), List.copyOf(failures), alerts);
    }

    private List<com.priceintel.domain.Offer> offersFor(RetailerCatalogAdapter adapter) {
        return importer.findKnownOffers(adapter.retailerName());
    }

    private String safeMessage(RuntimeException exception) {
        return exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
    }

    public record AdapterFailure(String retailer, String message) {}
    public record MarketCapabilities(List<String> markets, List<String> sources, boolean liveDataConfigured) {}
    public record IngestionReport(Instant startedAt, Instant completedAt,
                                  List<OfferImportService.ImportResult> imports,
                                  List<AdapterFailure> failures,
                                  AlertEvaluationService.EvaluationReport alertEvaluation) {}
}
