package com.wrinklewars.config;

import com.wrinklewars.services.AccountService;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.entities.UserAccount;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/** Upgrade before staff bootstrap and scheduled gameplay initialization. */
@Configuration
public class AccountErasureConfiguration {
    /**
     * Runs the erasure schema upgrade and removes legacy deleted-account tombstones
     * before the staff bootstrap runner executes.
     */
    @Bean @Order(15)
    CommandLineRunner upgradeAccountErasure(AccountService accounts, UserAccountRepository users) {
        return args -> {
            accounts.migrateErasureSchema();
            // Convert old V8.1.0 tombstones to physical deletions as well.
            for(UserAccount user:users.findAll())if(user.isDeleted())accounts.delete(user);
        };
    }
}
