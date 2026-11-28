package com.wrinklewars.repositories;

import com.wrinklewars.entities.AcceptedTradeCard;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AcceptedTradeCardRepository extends JpaRepository<AcceptedTradeCard, Long> {
    List<AcceptedTradeCard> findByTradeId(Long tradeId);
}
