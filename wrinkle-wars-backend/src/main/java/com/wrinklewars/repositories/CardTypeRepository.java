package com.wrinklewars.repositories;

import com.wrinklewars.entities.CardType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for card type records, including the queries declared below.
 */
public interface CardTypeRepository extends JpaRepository<CardType, Integer> {
    Optional<CardType> findByNameIgnoreCase(String name);
}
