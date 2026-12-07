package com.wrinklewars.repositories;

import com.wrinklewars.security.RememberMeToken;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/** Private credential persistence; account locks must precede device locks. */
public interface RememberMeTokenRepository extends JpaRepository<RememberMeToken,UUID> {
    @Query("select t.userId from RememberMeToken t where t.id=:id")
    Optional<Integer> ownerId(@Param("id") UUID id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RememberMeToken t where t.id=:id")
    Optional<RememberMeToken> findForUpdate(@Param("id") UUID id);
    @Modifying(flushAutomatically=true)
    @Query("delete from RememberMeToken t where t.userId=:uid")
    int revokeAll(@Param("uid") Integer uid);
    @Modifying(flushAutomatically=true)
    @Query("delete from RememberMeToken t where t.expiresAt<=:now")
    int deleteExpired(@Param("now") Instant now);
    long countByUserId(Integer userId);
    boolean existsByIdAndUserIdAndCredentialStampAndExpiresAtAfter(UUID id,Integer userId,String stamp,Instant now);
}
