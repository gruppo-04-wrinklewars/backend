package com.wrinklewars.repositories;

import com.wrinklewars.entities.ElderPackContents;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for elder pack contents records, including the queries declared below.
 */
public interface ElderPackContentsRepository extends JpaRepository<ElderPackContents, Integer> {
}
