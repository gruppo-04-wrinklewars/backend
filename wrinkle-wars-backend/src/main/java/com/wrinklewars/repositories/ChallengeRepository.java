package com.wrinklewars.repositories;

import com.wrinklewars.entities.Challenge;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

/**
 * Provides Spring Data persistence operations for challenge records, including the queries declared below.
 */
public interface ChallengeRepository extends JpaRepository<Challenge, Long> {
    /** Acquires a write lock on the challenge before a state transition. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Challenge s where s.id = :id")
    Optional<Challenge> findForUpdate(@Param("id") Long id);
    List<Challenge> findByChallengerIdOrOpponentIdOrderByCreatedAtDesc(
            Integer challengerId, Integer opponentId);
    boolean existsByChallengerIdAndOpponentIdAndStatus(
            Integer challengerId, Integer opponentId, String status);
}
