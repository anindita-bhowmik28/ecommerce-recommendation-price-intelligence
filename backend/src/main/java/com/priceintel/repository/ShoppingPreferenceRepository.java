package com.priceintel.repository;

import com.priceintel.domain.ShoppingPreference;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShoppingPreferenceRepository extends JpaRepository<ShoppingPreference, String> {}
