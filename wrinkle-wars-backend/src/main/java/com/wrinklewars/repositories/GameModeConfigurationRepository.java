package com.wrinklewars.repositories;

import com.wrinklewars.entities.GameModeConfiguration;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GameModeConfigurationRepository extends JpaRepository<GameModeConfiguration, Integer> {
    Optional<GameModeConfiguration> findByNameIgnoreCase(String name);
}
