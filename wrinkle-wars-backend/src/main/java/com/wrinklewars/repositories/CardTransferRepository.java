package com.wrinklewars.repositories;

import com.wrinklewars.entities.CardTransfer;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for card transfer records, including the queries declared below.
 */
public interface CardTransferRepository extends JpaRepository<CardTransfer, Long> {
}
