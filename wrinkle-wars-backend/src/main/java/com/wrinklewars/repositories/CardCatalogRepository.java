package com.wrinklewars.repositories;

import com.wrinklewars.entities.CardCatalog;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for card catalog records, including the queries declared below.
 */
public interface CardCatalogRepository extends JpaRepository<CardCatalog, Integer> {
    Optional<CardCatalog> findByNameIgnoreCase(String name);
}
