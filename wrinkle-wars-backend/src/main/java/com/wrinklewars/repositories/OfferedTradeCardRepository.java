package com.wrinklewars.repositories;

import com.wrinklewars.entities.OfferedTradeCard;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OfferedTradeCardRepository extends JpaRepository<OfferedTradeCard, Long> {
    List<OfferedTradeCard> findByTradeId(Long tradeId);
}
