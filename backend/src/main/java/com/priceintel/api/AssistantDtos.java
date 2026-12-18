package com.priceintel.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class AssistantDtos {
    private AssistantDtos() {}

    public record ChatRequest(@NotBlank @Size(max = 2000) String message,
                              @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{8,80}") String sessionId,
                              @Positive Long productId) {}
    public record SourceView(String title, String url) {}
    public record ChatResponse(String sessionId, String message, String provider, String model,
                               List<SourceView> sources, Long productId, Instant createdAt) {}
    public record CapabilityResponse(boolean available, boolean openai, boolean geminiFallback,
                                     boolean webResearch, String primaryModel) {}
    public record PreferenceRequest(@DecimalMin("0.01") BigDecimal maxBudget,
                                    @Size(max = 20) List<@Size(max = 100) String> preferredRetailers,
                                    @Size(max = 20) List<@Size(max = 100) String> avoidedRetailers,
                                    boolean freeShippingOnly,
                                    @Min(0) @Max(90) Integer maxDeliveryDays) {}
    public record PreferenceView(BigDecimal maxBudget, List<String> preferredRetailers,
                                 List<String> avoidedRetailers, boolean freeShippingOnly,
                                 Integer maxDeliveryDays, Instant updatedAt) {}
}
