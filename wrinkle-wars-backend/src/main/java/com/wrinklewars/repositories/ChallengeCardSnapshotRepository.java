package com.wrinklewars.repositories;

import com.wrinklewars.entities.ChallengeCardSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

/**
 * Provides Spring Data persistence operations for challenge card snapshot records, including the queries declared below.
 */
public interface ChallengeCardSnapshotRepository extends JpaRepository<ChallengeCardSnapshot, Long> {
    List<ChallengeCardSnapshot> findByChallengeIdOrderBySequence(Long challengeId);

    @Query("select c.cardInstanceId from ChallengeCardSnapshot c where c.userId = :userId " +
           "and c.challengeId in (select s.id from Challenge s where s.status = 'PENDING' and s.id in (select b.challengeId from ActiveBattle b))")
    List<Long> findInstancesInActiveBattlesForUser(@Param("userId") Integer userId);

    @Query("select c.cardInstanceId from ChallengeCardSnapshot c where " +
           "c.challengeId in (select s.id from Challenge s where s.status = 'PENDING' and s.id in (select b.challengeId from ActiveBattle b))")
    List<Long> findInstancesInActiveBattles();

}

