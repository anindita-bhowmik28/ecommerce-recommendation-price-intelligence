package com.priceintel.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductQueryServiceTest {

    @Test
    void matchesWordsRegardlessOfOrderPunctuationAndPluralForm() {
        var terms = ProductQueryService.searchTerms("women jeans");

        assertTrue(ProductQueryService.matchesText("Levi's Low Loose Women's Jeans", terms));
        assertTrue(ProductQueryService.matchesText("AE Super Low-Rise Kick Boot Jean Women's", terms));
    }

    @Test
    void matchesCommonCategorySynonymsWithoutAdmittingMensProducts() {
        var terms = ProductQueryService.searchTerms("women jeans");

        assertTrue(ProductQueryService.matchesText("Ladies H&M Wide High Denim", terms));
        assertFalse(ProductQueryService.matchesText("Levi's Men's 501 Original Jeans", terms));
    }

    @Test
    void ignoresShoppingIntentStopWords() {
        assertTrue(ProductQueryService.matchesText("Apple AirPods Pro 3",
                ProductQueryService.searchTerms("best AirPods Pro 3")));
    }

    @Test
    void countsPartialMatchesForNaturalMultiWordSearches() {
        var terms = ProductQueryService.searchTerms("laptop computer");

        assertTrue(ProductQueryService.matchedTermCount("Lenovo 15 inch Laptop", terms) >= 1);
    }
}
