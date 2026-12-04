package com.wrinklewars.repositories;
import com.wrinklewars.entities.ActiveBattle;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
/**
 * Provides Spring Data persistence operations for active battle records, including the queries declared below.
 */
public interface ActiveBattleRepository extends JpaRepository<ActiveBattle,Long> {
    @org.springframework.data.jpa.repository.Query("select b from ActiveBattle b where b.expectedEndAt <= :threshold and b.challenge.status = 'PENDING'")
    List<ActiveBattle> findByExpectedEndAtLessThanEqual(@org.springframework.data.repository.query.Param("threshold") Instant threshold);
}
