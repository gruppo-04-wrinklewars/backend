package com.wrinklewars.repositories;

import com.wrinklewars.entities.PackPurchase;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PackPurchaseRepository extends JpaRepository<PackPurchase, Long> {
    java.util.List<com.wrinklewars.entities.PackPurchase> findByUserIdOrderByPurchasedAtDesc(Integer userId);
    java.util.Optional<com.wrinklewars.entities.PackPurchase> findByIdAndUserId(Long id, Integer userId);
    long countByUserIdAndPackIdAndStatus(Integer userId, Integer packId, String status);

}


