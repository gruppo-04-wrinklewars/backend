package com.wrinklewars.repositories;

import com.wrinklewars.entities.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Account-scoped inbox access and atomic read-state transitions. */
public interface NotificationRepository extends JpaRepository<Notification,Long> {
    @EntityGraph(attributePaths="actorReference")
    Page<Notification> findByUserIdOrderByCreatedAtDescIdDesc(Integer userId, Pageable page);
    @EntityGraph(attributePaths="actorReference")
    Page<Notification> findByUserIdAndReadFalseOrderByCreatedAtDescIdDesc(Integer userId, Pageable page);
    long countByUserIdAndReadFalse(Integer userId);

    /** Keep the first read timestamp until the recipient explicitly marks the item unread. */
    @Modifying(flushAutomatically=true,clearAutomatically=true)
    @Query(value="UPDATE notifications SET is_read=:read, read_at=CASE WHEN :read THEN COALESCE(read_at,GREATEST(created_at,statement_timestamp())) ELSE NULL END WHERE id=:id AND user_id=:uid",nativeQuery=true)
    int setRead(@Param("uid") Integer userId,@Param("id") Long id,@Param("read") boolean read);

    @Modifying(flushAutomatically=true,clearAutomatically=true)
    @Query(value="UPDATE notifications SET is_read=true, read_at=GREATEST(created_at,statement_timestamp()) WHERE user_id=:uid AND NOT is_read",nativeQuery=true)
    int readAll(@Param("uid") Integer userId);
}
