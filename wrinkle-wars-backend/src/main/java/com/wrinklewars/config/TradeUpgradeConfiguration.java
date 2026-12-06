package com.wrinklewars.config;

import com.wrinklewars.services.SocialService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/** Optional, controlled legacy trade reconciliation. Disabled by default. */
@Configuration
public class TradeUpgradeConfiguration {
    @Bean @Order(43)
    public CommandLineRunner legacyTradeUpgrade(SocialService social,@Value("${ww.trades.cancel-legacy-pending:false}") boolean enabled) {
        return args -> {
            if(enabled) {
                int count=social.cancelLegacyPendingTrades();
                System.getLogger(TradeUpgradeConfiguration.class.getName()).log(System.Logger.Level.INFO,"Legacy pending trades cancelled: {0}",count);
            }
        };
    }
}
