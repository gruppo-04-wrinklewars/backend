package com.wrinklewars.config;

import com.wrinklewars.services.CatalogImageSeedService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;

/** Imports an optional reviewed classpath bundle after GameDataConfiguration (order 10). */
@Configuration
public class CatalogImageSeedConfiguration {
    @Bean @Order(15)
    CommandLineRunner catalogArtworkSeed(CatalogImageSeedService seed,
        @Value("${ww.catalog-artwork.seed-enabled:true}") boolean enabled) {
        return args -> {
            if (!enabled) return;
            var result = seed.importManifest(new ClassPathResource("catalog-artwork/manifest.tsv"));
            System.getLogger(CatalogImageSeedConfiguration.class.getName()).log(System.Logger.Level.INFO,
                "Catalog artwork seed: imported={0}, preserved={1}", result.imported(), result.preserved());
        };
    }
}
