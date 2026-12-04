package com.wrinklewars.repositories;

import com.wrinklewars.entities.CardPack;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * Provides Spring Data persistence operations for card pack records, including the queries declared below.
 */
public interface CardPackRepository extends JpaRepository<CardPack, Integer> {
    Optional<CardPack> findByName(String name);
}
