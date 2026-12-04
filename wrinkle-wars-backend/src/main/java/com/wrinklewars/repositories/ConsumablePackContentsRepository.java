package com.wrinklewars.repositories;

import com.wrinklewars.entities.ConsumablePackContents;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for consumable pack contents records, including the queries declared below.
 */
public interface ConsumablePackContentsRepository extends JpaRepository<ConsumablePackContents, Integer> {
}
