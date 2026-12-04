package com.wrinklewars.repositories;

import com.wrinklewars.entities.ConsumableCategory;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for consumable category records, including the queries declared below.
 */
public interface ConsumableCategoryRepository extends JpaRepository<ConsumableCategory, Integer> {
}
