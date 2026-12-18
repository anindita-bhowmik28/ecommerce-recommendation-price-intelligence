package com.priceintel.service;

import com.priceintel.domain.Product;
import com.priceintel.ingestion.ExternalOffer;
import com.priceintel.repository.ProductRepository;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class ProductIdentityService {
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
    private final ProductRepository products;

    public ProductIdentityService(ProductRepository products) { this.products = products; }

    public Product resolve(ExternalOffer source) {
        String gtin = cleanIdentifier(source.gtin());
        String identityKey = identityKey(source);
        Product product = gtin == null ? null : products.findByGtin(gtin).orElse(null);
        if (product == null) product = products.findByIdentityKey(identityKey).orElse(null);
        if (product == null) product = new Product();
        product.setName(source.productName().trim());
        product.setBrand(valueOr(source.brand(), "Unknown"));
        product.setCategory(valueOr(source.category(), "Other"));
        product.setSlug(uniqueSlug(identityKey));
        product.setGtin(gtin);
        product.setManufacturerPartNumber(cleanIdentifier(source.manufacturerPartNumber()));
        product.setIdentityKey(identityKey);
        product.setImageUrl(source.imageUrl());
        if (product.getSourceProductId() == null || product.getSourceProductId().isBlank()) {
            product.setSourceProductId(source.providerProductId());
        }
        product.setUpdatedAt(Instant.now());
        return products.save(product);
    }

    String identityKey(ExternalOffer source) {
        String gtin = cleanIdentifier(source.gtin());
        if (gtin != null) return "gtin:" + gtin;
        String mpn = cleanIdentifier(source.manufacturerPartNumber());
        if (mpn != null) return "mpn:" + normalize(source.brand()) + ':' + normalize(mpn);
        return "name:" + normalize(source.brand()) + ':' + normalize(source.productName());
    }

    private String uniqueSlug(String identityKey) {
        String normalized = normalize(identityKey).replace(':', '-');
        return normalized.length() > 180 ? normalized.substring(0, 180) : normalized;
    }

    private String normalize(String value) {
        String ascii = Normalizer.normalize(valueOr(value, "unknown"), Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return NON_ALNUM.matcher(ascii).replaceAll("-").replaceAll("(^-|-$)", "");
    }

    private String cleanIdentifier(String value) {
        if (value == null || value.isBlank()) return null;
        String clean = value.trim().replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        return clean.isBlank() ? null : clean;
    }

    private String valueOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
