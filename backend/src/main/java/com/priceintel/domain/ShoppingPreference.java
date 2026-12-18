package com.priceintel.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "shopping_preferences")
public class ShoppingPreference {
    @Id @Column(name = "owner_username", length = 320)
    private String ownerUsername;
    @Column(name = "max_budget", precision = 12, scale = 2)
    private BigDecimal maxBudget;
    @Column(name = "preferred_retailers", length = 1000)
    private String preferredRetailers;
    @Column(name = "avoided_retailers", length = 1000)
    private String avoidedRetailers;
    @Column(name = "free_shipping_only", nullable = false)
    private boolean freeShippingOnly;
    @Column(name = "max_delivery_days")
    private Integer maxDeliveryDays;
    @Column(nullable = false)
    private Instant updatedAt;

    public String getOwnerUsername() { return ownerUsername; }
    public void setOwnerUsername(String ownerUsername) { this.ownerUsername = ownerUsername; }
    public BigDecimal getMaxBudget() { return maxBudget; }
    public void setMaxBudget(BigDecimal maxBudget) { this.maxBudget = maxBudget; }
    public String getPreferredRetailers() { return preferredRetailers; }
    public void setPreferredRetailers(String preferredRetailers) { this.preferredRetailers = preferredRetailers; }
    public String getAvoidedRetailers() { return avoidedRetailers; }
    public void setAvoidedRetailers(String avoidedRetailers) { this.avoidedRetailers = avoidedRetailers; }
    public boolean isFreeShippingOnly() { return freeShippingOnly; }
    public void setFreeShippingOnly(boolean freeShippingOnly) { this.freeShippingOnly = freeShippingOnly; }
    public Integer getMaxDeliveryDays() { return maxDeliveryDays; }
    public void setMaxDeliveryDays(Integer maxDeliveryDays) { this.maxDeliveryDays = maxDeliveryDays; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
