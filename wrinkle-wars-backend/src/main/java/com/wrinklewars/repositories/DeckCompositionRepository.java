package com.wrinklewars.repositories;

import com.wrinklewars.entities.DeckComposition;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * Provides Spring Data persistence operations for deck composition records, including the queries declared below.
 */
public interface DeckCompositionRepository extends JpaRepository<DeckComposition, Long> {
    List<DeckComposition> findByDeckId(Long deckId);
}
