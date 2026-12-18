package com.priceintel.ingestion;

import com.priceintel.domain.Offer;
import java.util.List;
import java.util.Set;

/** Boundary implemented only by authorized retailer APIs or licensed feeds. */
public interface RetailerCatalogAdapter {
    String retailerName();
    default boolean configured() { return true; }
    Set<String> supportedMarkets();
    boolean supportsMarket(String countryCode);
    RetailerOfferBatch search(String query, String countryCode);
    default java.util.Optional<RetailerOfferBatch> productOffers(String providerProductId, String countryCode) {
        return java.util.Optional.empty();
    }
    RetailerOfferBatch refresh(List<Offer> knownOffers);
}
