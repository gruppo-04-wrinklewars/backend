package com.wrinklewars.repositories;

import com.wrinklewars.entities.Trade;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Provides Spring Data persistence operations for trade records, including the queries declared below.
 */
public interface TradeRepository extends JpaRepository<Trade, Long> {
    /** Acquires a write lock on the trade before changing its state or transferring cards. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Trade s where s.id = :id")
    Optional<Trade> findForUpdate(@Param("id") Long id);
    java.util.List<Trade> findBySenderIdAndStatus(Integer senderId,String status);
    /** Bounded participant history in stable newest-first order. */
    @Query("select t from Trade t where t.senderId=:uid or t.recipientId=:uid order by t.createdAt desc,t.id desc")
    java.util.List<Trade> history(@Param("uid") Integer uid,org.springframework.data.domain.Pageable page);
    interface Participants {Integer getSenderId();Integer getRecipientId();}
    @Query("select t.senderId as senderId,t.recipientId as recipientId from Trade t where t.id=:id")
    Optional<Participants> findParticipants(@Param("id") Long id);
    @Query("select t.id from Trade t where t.senderId=:sender and t.status='PENDING' order by t.id")
    java.util.List<Long> pendingIdsBySender(@Param("sender") Integer sender);
    @Query("select t.id from Trade t where t.status='PENDING' and (t.senderId=:uid or t.recipientId=:uid) order by t.id")
    java.util.List<Long> pendingIdsForParticipant(@Param("uid") Integer uid);
    @Query("select t.id from Trade t where t.status='PENDING' and t.expiresAt<=:now order by t.id")
    java.util.List<Long> expiredPendingIds(@Param("now") java.time.Instant now);
    @Query("select t.id from Trade t where t.status='PENDING' order by t.id")
    java.util.List<Long> pendingIds();
}
