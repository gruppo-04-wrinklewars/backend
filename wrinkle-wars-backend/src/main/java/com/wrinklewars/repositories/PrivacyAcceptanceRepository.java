package com.wrinklewars.repositories;
import com.wrinklewars.entities.PrivacyAcceptance;
import org.springframework.data.jpa.repository.JpaRepository;
/**
 * Provides Spring Data persistence operations for privacy acceptance records, including the queries declared below.
 */
public interface PrivacyAcceptanceRepository extends JpaRepository<PrivacyAcceptance,Long> {}
