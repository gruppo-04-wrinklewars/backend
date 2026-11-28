package com.wrinklewars.repositories;

import com.wrinklewars.entities.PurchasedCard;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchasedCardRepository extends JpaRepository<PurchasedCard, Long> {
    java.util.List<com.wrinklewars.entities.PurchasedCard> findByPurchaseId(Long purchaseId);

}

