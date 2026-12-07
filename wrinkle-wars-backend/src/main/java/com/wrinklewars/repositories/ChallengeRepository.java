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
    /** Summary projection: no entity, seed, battle log or avatar binary is selected. */
    interface BattleRow {
        Long getId(); String getMode(); java.time.Instant getCreatedAt(); Integer getOpponentId();
        String getOpponentName(); Boolean getChallenger(); Short getPlayerHousePoints();
        Short getOpponentHousePoints(); Short getTurns(); Integer getWinnerId(); String getOutcome(); String getReason();
    }
    @Query("""
        select c.id as id, g.name as mode, c.completedAt as createdAt,
        case when c.challengerId=:uid then case when o.deletedAt is null then o.id else null end
             else case when a.deletedAt is null then a.id else null end end as opponentId,
        case when c.challengerId=:uid then case when o.id is null or o.deletedAt is not null then 'Account eliminato' else o.username end
             else case when a.id is null or a.deletedAt is not null then 'Account eliminato' else a.username end end as opponentName,
        case when c.challengerId=:uid then true else false end as challenger,
        case when c.challengerId=:uid then c.challengerHousePoints else c.opponentHousePoints end as playerHousePoints,
        case when c.challengerId=:uid then c.opponentHousePoints else c.challengerHousePoints end as opponentHousePoints,
        c.totalTurns as turns, case when w.deletedAt is null then w.id else null end as winnerId,
        case when c.winnerId=:uid then 'VITTORIA' when c.winnerId is null and coalesce(c.deletedWinner,false)=false then 'PAREGGIO' else 'SCONFITTA' end as outcome,
        c.endReason as reason
        from Challenge c join c.gameModeReference g left join c.challengerReference a
        left join c.opponentReference o left join c.winnerReference w
        where c.status='COMPLETED' and (c.challengerId=:uid or c.opponentId=:uid)
        order by c.completedAt desc,c.id desc
        """)
    List<BattleRow> history(@Param("uid") Integer uid,org.springframework.data.domain.Pageable page);
    @Query("select count(c.id) from Challenge c where c.status='COMPLETED' and (c.challengerId=:uid or c.opponentId=:uid)")
    long completedCount(@Param("uid") Integer uid);
    @Query("select count(c.id) from Challenge c where c.status='COMPLETED' and c.winnerId=:uid and (c.challengerId=:uid or c.opponentId=:uid)")
    long wonCount(@Param("uid") Integer uid);
    /** Only the scalar fields required by the existing daily distinct-opponent rule. */
    interface RewardRow {
        Long getId(); Integer getChallengerId(); Integer getOpponentId();
        java.time.Instant getCompletedAt(); String getErasedOpponentSlotKey();
    }
    @Query("""
        select c.id as id,c.challengerId as challengerId,c.opponentId as opponentId,
        c.completedAt as completedAt,c.erasedOpponentSlotKey as erasedOpponentSlotKey
        from Challenge c where c.status='COMPLETED' and (c.challengerId=:uid or c.opponentId=:uid)
        and c.completedAt>=:start and c.completedAt<:end
        """)
    List<RewardRow> dailyRewardRows(@Param("uid") Integer uid,@Param("start") java.time.Instant start,@Param("end") java.time.Instant end);
    List<Challenge> findByChallengerIdAndStatus(Integer challengerId,String status);
    @Query("select c.id from Challenge c where c.status='PENDING' and (c.challengerId=:uid or c.opponentId=:uid) order by c.id")
    List<Long> pendingIdsForParticipant(@Param("uid") Integer uid);
    @Query("select c.id from Challenge c where c.status='PENDING' and c.expiresAt<=:now order by c.id")
    List<Long> expiredPendingIds(@Param("now") java.time.Instant now);
    boolean existsByChallengerIdAndOpponentIdAndStatus(
            Integer challengerId, Integer opponentId, String status);
}
