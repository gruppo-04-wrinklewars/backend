package com.wrinklewars.repositories;

import com.wrinklewars.entities.NoteType;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for note type records, including the queries declared below.
 */
public interface NoteTypeRepository extends JpaRepository<NoteType, Integer> {
}
