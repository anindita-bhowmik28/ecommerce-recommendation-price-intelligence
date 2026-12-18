package com.priceintel.ingestion;

import com.priceintel.config.MarketplaceProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class RapidApiProductSearchAdapterTest {
    @Test
    void mapsLiveProductsAndExcludesDisabledRetailers() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        var properties = new MarketplaceProperties(Duration.ofSeconds(2), 1, "test-key",
                "real-time-product-search.p.rapidapi.com", 20, List.of("eBay", "Best Buy"));
        var adapter = new RapidApiProductSearchAdapter(properties, builder.build());

        server.expect(once(), method(HttpMethod.GET))
                .andExpect(queryParam("q", "airpods"))
                .andExpect(queryParam("country", "us"))
                .andRespond(withSuccess("""
                        {"status":"OK","data":{"products":[
                          {"product_id":"walmart-1","product_title":"Apple AirPods Pro 3","price":"$149.00",
                           "product_page_url":"https://shopping.example/walmart","on_sale":true,
                           "discount_percent":"40% OFF","product_photos":["https://images.example/airpods.jpg"],
                           "store_name":"Walmart","product_rating":4.7,"product_num_reviews":36000,
                           "shipping":"Free delivery"},
                          {"product_id":"ebay-1","product_title":"Apple AirPods Pro","price":"$40.00",
                           "product_page_url":"https://shopping.example/ebay","store_name":"eBay"}
                        ]}}
                        """, MediaType.APPLICATION_JSON));

        RetailerOfferBatch batch = adapter.search("airpods", "US");

        assertThat(batch.retailerName()).isEqualTo("Google Shopping via RapidAPI");
        assertThat(batch.offers()).singleElement().satisfies(offer -> {
            assertThat(offer.productName()).isEqualTo("Apple AirPods Pro 3");
            assertThat(offer.brand()).isEqualTo("Apple");
            assertThat(offer.retailerName()).isEqualTo("Walmart");
            assertThat(offer.price()).isEqualByComparingTo(new BigDecimal("149.00"));
            assertThat(offer.shippingCost()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(offer.dealLabel()).isEqualTo("40% OFF");
        });
        server.verify();
    }

    @Test
    void mapsExactProductOffersWithRetailerIcons() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        var properties = new MarketplaceProperties(Duration.ofSeconds(2), 1, "test-key",
                "real-time-product-search.p.rapidapi.com", 20, List.of());
        var adapter = new RapidApiProductSearchAdapter(properties, builder.build());

        server.expect(once(), method(HttpMethod.GET))
                .andExpect(queryParam("product_id", "provider-product-1"))
                .andExpect(queryParam("country", "us"))
                .andRespond(withSuccess("""
                        {"status":"OK","data":{"product_id":"provider-product-1",
                          "product_title":"Apple AirPods Pro 3","product_photos":["https://images.example/item.jpg"],
                          "product_attributes":{"Brand":"Apple"},"offers":[
                            {"offer_id":"target-1","offer_page_url":"https://target.example/item","price":"$149.99",
                             "percent_off":"40% off","shipping":"Free delivery","store_name":"Target",
                             "store_rating":"4.5/5","store_review_count":1800,
                             "store_favicon":"https://target.example/favicon.ico"},
                            {"offer_id":"walmart-1","offer_page_url":"https://walmart.example/item","price":"$149.00",
                             "shipping":"Free next-day delivery","store_name":"Walmart",
                             "store_rating":"4.4/5","store_review_count":3100,
                             "store_favicon":"https://walmart.example/favicon.ico"}
                          ]}}
                        """, MediaType.APPLICATION_JSON));

        RetailerOfferBatch batch = adapter.productOffers("provider-product-1", "US").orElseThrow();

        assertThat(batch.offers()).hasSize(2).extracting(ExternalOffer::retailerName)
                .containsExactly("Target", "Walmart");
        assertThat(batch.offers().getFirst().retailerIconUrl()).isEqualTo("https://target.example/favicon.ico");
        assertThat(batch.offers().getFirst().providerProductId()).isEqualTo("provider-product-1");
        server.verify();
    }
}
