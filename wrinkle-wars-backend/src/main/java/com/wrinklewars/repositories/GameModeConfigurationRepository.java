package com.wrinklewars.repositories;

import com.wrinklewars.entities.GameModeConfiguration;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for game mode configuration records, including the queries declared below.
 */
public interface GameModeConfigurationRepository extends JpaRepository<GameModeConfiguration, Integer> {
    Optional<GameModeConfiguration> findByNameIgnoreCase(String name);
}
