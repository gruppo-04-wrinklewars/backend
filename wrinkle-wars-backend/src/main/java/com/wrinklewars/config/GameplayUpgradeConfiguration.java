package com.wrinklewars.config;

import com.wrinklewars.services.AuthService;
import com.wrinklewars.services.GameService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/** Idempotent upgrade after catalog and staff initialization. */
@Configuration
public class GameplayUpgradeConfiguration {
    @Bean @Order(30)
    CommandLineRunner upgradeGameplay(AuthService auth, GameService game) {
        return args -> {game.clearObsoleteLocks();auth.initializeStaffResources();};
    }
}
