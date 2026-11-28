package com.wrinklewars.repositories;

import com.wrinklewars.entities.Deck;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;

public interface DeckRepository extends JpaRepository<Deck, Long> {
    Optional<Deck> findByUserIdAndNameAndGameModeId(
            Integer userId, String name, Integer gameModeId);
    List<Deck> findByUserIdOrderByUpdatedAtDesc(Integer userId);
    long countByUserId(Integer userId);

}

