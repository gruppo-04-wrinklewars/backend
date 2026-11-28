package com.wrinklewars.repositories;

import com.wrinklewars.entities.DeckComposition;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DeckCompositionRepository extends JpaRepository<DeckComposition, Long> {
    List<DeckComposition> findByDeckId(Long deckId);
}
