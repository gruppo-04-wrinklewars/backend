package com.wrinklewars.repositories;

import com.wrinklewars.entities.ConsumableCard;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for consumable card records, including the queries declared below.
 */
public interface ConsumableCardRepository extends JpaRepository<ConsumableCard, Integer> {
    java.util.Optional<com.wrinklewars.entities.ConsumableCard> findByCardId(Integer cardId);

}

