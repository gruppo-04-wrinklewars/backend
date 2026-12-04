package com.wrinklewars.repositories;

import com.wrinklewars.entities.FactionCatalog;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for faction catalog records, including the queries declared below.
 */
public interface FactionCatalogRepository extends JpaRepository<FactionCatalog, Integer> {
    Optional<FactionCatalog> findByNameIgnoreCase(String name);
}
