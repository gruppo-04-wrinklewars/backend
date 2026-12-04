package com.wrinklewars.repositories;

import com.wrinklewars.entities.ElderCard;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * Provides Spring Data persistence operations for elder card records, including the queries declared below.
 */
public interface ElderCardRepository extends JpaRepository<ElderCard, Integer> {
    Optional<ElderCard> findByCardId(Integer cardId);
}
