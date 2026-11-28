package com.wrinklewars.repositories;

import com.wrinklewars.entities.RarityCatalog;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RarityCatalogRepository extends JpaRepository<RarityCatalog, Integer> {
    Optional<RarityCatalog> findByNameIgnoreCase(String name);
}
