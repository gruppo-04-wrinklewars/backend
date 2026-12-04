package com.wrinklewars.repositories;

import com.wrinklewars.entities.FactionAdvantage;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for faction advantage records, including the queries declared below.
 */
public interface FactionAdvantageRepository extends JpaRepository<FactionAdvantage, Integer> {
}
