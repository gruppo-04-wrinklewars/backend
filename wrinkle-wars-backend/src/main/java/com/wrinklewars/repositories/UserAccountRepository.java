package com.wrinklewars.repositories;

import com.wrinklewars.entities.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

/**
 * Provides Spring Data persistence operations for user account records, including the queries declared below.
 */
public interface UserAccountRepository extends JpaRepository<UserAccount, Integer> {
    /** Locks the account row by ID before a concurrent write can change the same account. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from UserAccount u where u.id = :id")
    Optional<UserAccount> findForUpdate(@org.springframework.data.repository.query.Param("id") Integer id);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from UserAccount u where lower(u.email) = lower(:email)")
    Optional<UserAccount> findByEmailForUpdate(@org.springframework.data.repository.query.Param("email") String email);
    /** Locks the account owning the current token before a reset consumes it. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from UserAccount u where u.passwordResetTokenHash = :hash")
    Optional<UserAccount> findByResetTokenForUpdate(@org.springframework.data.repository.query.Param("hash") String hash);
    /** Backfills legacy rows from their known current streak, without lowering recorded maxima. */
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("update UserAccount u set u.bestStreak=u.dailyStreak, u.version=u.version+1 where u.bestStreak<u.dailyStreak")
    int initializeBestStreak();
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCase(String username);
    Optional<UserAccount> findByEmailIgnoreCase(String email);
    java.util.Optional<com.wrinklewars.entities.UserAccount> findByUsernameIgnoreCase(String username);

}

