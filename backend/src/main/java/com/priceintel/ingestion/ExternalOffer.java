package com.priceintel.ingestion;

import java.math.BigDecimal;

public record ExternalOffer(
        String productName,
        String brand,
        String category,
        String gtin,
        String manufacturerPartNumber,
        String imageUrl,
        String providerProductId,
        String retailerName,
        String retailerIconUrl,
        String externalId,
        String countryCode,
        BigDecimal price,
        String currency,
        BigDecimal shippingCost,
        int trustScore,
        int popularityScore,
        boolean available,
        int deliveryDays,
        String dealLabel,
        String productUrl,
        java.time.Instant sourceUpdatedAt) {
}
