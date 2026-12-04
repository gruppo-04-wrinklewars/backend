package com.wrinklewars.repositories;
import com.wrinklewars.entities.SupportMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
/**
 * Provides Spring Data persistence operations for support message records, including the queries declared below.
 */
public interface SupportMessageRepository extends JpaRepository<SupportMessage,Long>{
    List<SupportMessage> findByUserIdOrderByCreatedAtDesc(Integer userId);
    long countByEmailIgnoreCaseAndCreatedAtAfter(String email,Instant limit);
}
