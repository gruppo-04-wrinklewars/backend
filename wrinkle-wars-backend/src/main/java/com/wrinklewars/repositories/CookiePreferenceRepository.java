package com.wrinklewars.repositories;
import com.wrinklewars.entities.CookiePreference;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
/**
 * Provides Spring Data persistence operations for cookie preference records, including the queries declared below.
 */
public interface CookiePreferenceRepository extends JpaRepository<CookiePreference,Long>{
    Optional<CookiePreference> findByUserId(Integer userId);
}
