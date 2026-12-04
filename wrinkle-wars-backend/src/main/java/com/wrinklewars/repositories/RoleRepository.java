package com.wrinklewars.repositories;

import com.wrinklewars.entities.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * Provides Spring Data persistence operations for role records, including the queries declared below.
 */
public interface RoleRepository extends JpaRepository<Role, Integer> {
    Optional<Role> findByNameIgnoreCase(String name);
}
