package com.priceintel.service;

import com.priceintel.api.ProductDtos.*;
import com.priceintel.domain.Offer;
import com.priceintel.domain.Product;
import com.priceintel.exception.ResourceNotFoundException;
import com.priceintel.repository.PriceSnapshotRepository;
import com.priceintel.repository.ProductRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;

@Service
@Transactional(readOnly = true)
public class ProductQueryService {
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
    private static final Set<String> STOP_WORDS = Set.of("a", "an", "and", "best", "buy", "cheap", "for", "in", "of", "on", "the", "with");
    private static final Map<String, Set<String>> SEARCH_SYNONYMS = Map.of(
            "woman", Set.of("woman", "women", "lady", "female"),
            "women", Set.of("woman", "women", "lady", "female"),
            "lady", Set.of("woman", "women", "lady", "female"),
            "jean", Set.of("jean", "denim")
    );
    private final ProductRepository products;
    private final PriceSnapshotRepository snapshots;
    private final ProductRecommendationService ranking;

    public ProductQueryService(ProductRepository products, PriceSnapshotRepository snapshots,
                               ProductRecommendationService ranking) {
        this.products = products;
        this.snapshots = snapshots;
        this.ranking = ranking;
    }

    @Cacheable(cacheNames = "product-search", key = "#query.toLowerCase() + ':' + #country.toUpperCase()")
    public List<ProductSearchResult> search(String query, String country) {
        List<String> terms = searchTerms(query);
        int requiredMatches = Math.max(1, (terms.size() + 1) / 2);
        Map<Long, Product> candidates = new LinkedHashMap<>();
        (terms.isEmpty() ? List.of(normalize(query)) : terms).stream()
                .flatMap(term -> products.searchCandidatesInMarket(term, country).stream())
                .forEach(product -> candidates.putIfAbsent(product.getId(), product));
        return candidates.values().stream()
                .filter(product -> matchedTermCount(productText(product), terms) >= requiredMatches)
                .sorted(Comparator
                        .comparingInt((Product product) -> matchedTermCount(productText(product), terms)).reversed()
                        .thenComparing(Product::getUpdatedAt, Comparator.reverseOrder()))
                .map(product -> {
            var offers = marketOffers(product, country);
            var best = offers.stream().min(Comparator.comparing(ranking::totalPrice)).orElseThrow();
            return new ProductSearchResult(product.getId(), product.getName(), product.getBrand(),
                    product.getCategory(), ranking.totalPrice(best), best.getCurrency(), offers.size(),
                    product.getImageUrl(), best.getLastSeenAt());
        }).toList();
    }

    static List<String> searchTerms(String query) {
        return Arrays.stream(normalize(query).split(" "))
                .filter(term -> !term.isBlank() && !STOP_WORDS.contains(term))
                .map(ProductQueryService::singularize)
                .distinct()
                .toList();
    }

    static boolean matchesText(String text, List<String> terms) {
        return matchedTermCount(text, terms) == terms.size();
    }

    static int matchedTermCount(String text, List<String> terms) {
        Set<String> words = Arrays.stream(normalize(text).split(" "))
                .filter(word -> !word.isBlank())
                .map(ProductQueryService::singularize)
                .collect(java.util.stream.Collectors.toSet());
        return (int) terms.stream().filter(term -> SEARCH_SYNONYMS.getOrDefault(term, Set.of(term)).stream()
                .map(ProductQueryService::singularize)
                .anyMatch(words::contains)).count();
    }

    private String productText(Product product) {
        return product.getName() + " " + product.getBrand() + " " + product.getCategory();
    }

    private static String normalize(String value) {
        String ascii = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return NON_ALNUM.matcher(ascii).replaceAll(" ").trim();
    }

    private static String singularize(String value) {
        if (value.length() > 3 && value.endsWith("ies")) return value.substring(0, value.length() - 3) + "y";
        if (value.length() > 3 && value.endsWith("s") && !value.endsWith("ss")) return value.substring(0, value.length() - 1);
        return value;
    }

    @Cacheable(cacheNames = "recommendations", key = "#id + ':' + #country.toUpperCase()")
    public RecommendationResponse recommendations(Long id, String country) {
        Product product = products.findInMarket(id, country)
                .orElseThrow(() -> new ResourceNotFoundException("Product " + id + " is unavailable in " + country));
        var ranked = ranking.rankOffers(marketOffers(product, country));
        var results = java.util.stream.IntStream.range(0, ranked.size()).mapToObj(index -> {
            var scored = ranked.get(index);
            Offer offer = scored.offer();
            return new RankedOffer(offer.getId(), index + 1, offer.getRetailerName(), offer.getCountryCode(),
                    offer.getCurrency(), offer.getPrice(), offer.getShippingCost(), ranking.totalPrice(offer),
                    scored.score(), offer.isAvailability(), offer.getDeliveryDays(), offer.getDealLabel(),
                    offer.getProductUrl(), offer.getRetailerIconUrl(), offer.getLastSeenAt(), scored.breakdown(), scored.reasons());
        }).toList();
        return new RecommendationResponse(product.getId(), product.getName(), product.getBrand(),
                country.toUpperCase(), product.getImageUrl(), "weighted-v2-live", results);
    }

    public PriceHistoryResponse priceHistory(Long productId, Long offerId, int days) {
        Product product = products.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product " + productId + " was not found"));
        Offer offer = product.getOffers().stream().filter(item -> item.getId().equals(offerId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Offer " + offerId + " was not found for product " + productId));
        var points = snapshots.findByOfferIdAndCapturedAtAfterOrderByCapturedAt(
                        offerId, Instant.now().minus(days, ChronoUnit.DAYS)).stream()
                .map(snapshot -> new PricePoint(snapshot.getCapturedAt(), snapshot.getPrice())).toList();
        return new PriceHistoryResponse(offerId, offer.getRetailerName(), offer.getCurrency(), points);
    }

    private List<Offer> marketOffers(Product product, String country) {
        Map<String, Offer> byRetailer = new LinkedHashMap<>();
        product.getOffers().stream()
                .filter(o -> o.getCountryCode().equalsIgnoreCase(country))
                .filter(Offer::isAvailability)
                .forEach(offer -> byRetailer.merge(offer.getRetailerName().trim().toLowerCase(Locale.ROOT),
                        offer, this::betterRetailerOffer));
        return List.copyOf(byRetailer.values());
    }

    private Offer betterRetailerOffer(Offer left, Offer right) {
        int price = ranking.totalPrice(left).compareTo(ranking.totalPrice(right));
        if (price < 0) return left;
        if (price > 0) return right;
        if (left.getRetailerIconUrl() == null && right.getRetailerIconUrl() != null) return right;
        if (right.getRetailerIconUrl() == null && left.getRetailerIconUrl() != null) return left;
        return left.getLastSeenAt().isAfter(right.getLastSeenAt()) ? left : right;
    }
}
