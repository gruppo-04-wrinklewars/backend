package com.wrinklewars.repositories;

import com.wrinklewars.entities.ConsumableCard;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsumableCardRepository extends JpaRepository<ConsumableCard, Integer> {
    java.util.Optional<com.wrinklewars.entities.ConsumableCard> findByCardId(Integer cardId);

}

