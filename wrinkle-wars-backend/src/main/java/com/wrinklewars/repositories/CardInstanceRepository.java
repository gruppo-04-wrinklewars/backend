package com.wrinklewars.repositories;

import com.wrinklewars.entities.CardInstance;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

/**
 * Provides Spring Data persistence operations for card instance records, including the queries declared below.
 */
public interface CardInstanceRepository extends JpaRepository<CardInstance, Long> {
    /** Releases stale challenge reservations and increments their versions so outdated writes cannot silently overwrite the change. */
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = false, flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query(value="""
        UPDATE card_instances i SET status='AVAILABLE', version=version+1
        WHERE i.status='LOCKED_CHALLENGE' AND NOT EXISTS (
            SELECT 1 FROM challenge_card_snapshots s JOIN challenges c ON c.id=s.challenge_id
            JOIN active_battles b ON b.challenge_id=c.id
            WHERE c.status='PENDING' AND s.user_id=i.user_id AND s.card_instance_id=i.id)
        """,nativeQuery=true)
    int releaseObsoleteChallengeLocks();

    List<CardInstance> findByUserIdAndStatus(Integer userId, String status);
    List<CardInstance> findByUserId(Integer userId);
    @org.springframework.data.jpa.repository.Query("select count(distinct c.cardId) from CardInstance c where c.userId=:uid")
    long uniqueModelCount(@org.springframework.data.repository.query.Param("uid") Integer uid);
    Optional<CardInstance> findFirstByUserIdAndCardIdAndStatus(
            Integer userId, Integer cardId, String status);
}
