package com.wrinklewars.repositories;

import com.wrinklewars.entities.CardType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CardTypeRepository extends JpaRepository<CardType, Integer> {
    Optional<CardType> findByNameIgnoreCase(String name);
}
