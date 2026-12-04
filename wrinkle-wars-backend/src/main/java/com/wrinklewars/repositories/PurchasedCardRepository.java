package com.wrinklewars.repositories;

import com.wrinklewars.entities.PurchasedCard;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for purchased card records, including the queries declared below.
 */
public interface PurchasedCardRepository extends JpaRepository<PurchasedCard, Long> {
    java.util.List<com.wrinklewars.entities.PurchasedCard> findByPurchaseId(Long purchaseId);

}

