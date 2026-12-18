package com.priceintel.service;

import com.priceintel.api.AssistantDtos.PreferenceRequest;
import com.priceintel.api.AssistantDtos.PreferenceView;
import com.priceintel.domain.ShoppingPreference;
import com.priceintel.repository.ShoppingPreferenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@Service
public class ShoppingPreferenceService {
    private final ShoppingPreferenceRepository preferences;
    public ShoppingPreferenceService(ShoppingPreferenceRepository preferences) { this.preferences = preferences; }

    @Transactional(readOnly = true)
    public PreferenceView get(String owner) {
        return preferences.findById(owner).map(this::view)
                .orElse(new PreferenceView(null, List.of(), List.of(), false, null, null));
    }

    @Transactional
    public PreferenceView save(String owner, PreferenceRequest request) {
        var preference = preferences.findById(owner).orElseGet(ShoppingPreference::new);
        preference.setOwnerUsername(owner);
        preference.setMaxBudget(request.maxBudget());
        preference.setPreferredRetailers(join(request.preferredRetailers()));
        preference.setAvoidedRetailers(join(request.avoidedRetailers()));
        preference.setFreeShippingOnly(request.freeShippingOnly());
        preference.setMaxDeliveryDays(request.maxDeliveryDays());
        preference.setUpdatedAt(Instant.now());
        return view(preferences.save(preference));
    }

    private PreferenceView view(ShoppingPreference value) {
        return new PreferenceView(value.getMaxBudget(), split(value.getPreferredRetailers()),
                split(value.getAvoidedRetailers()), value.isFreeShippingOnly(),
                value.getMaxDeliveryDays(), value.getUpdatedAt());
    }
    private String join(List<String> values) {
        return values == null ? "" : values.stream().map(String::trim).filter(v -> !v.isBlank()).distinct().reduce((a,b) -> a + "," + b).orElse("");
    }
    private List<String> split(String value) {
        return value == null || value.isBlank() ? List.of() : Arrays.stream(value.split(",")).map(String::trim).filter(v -> !v.isBlank()).toList();
    }
}
