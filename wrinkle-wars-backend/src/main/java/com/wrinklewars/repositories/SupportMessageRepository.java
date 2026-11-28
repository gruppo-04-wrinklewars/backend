package com.wrinklewars.repositories;
import com.wrinklewars.entities.SupportMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
public interface SupportMessageRepository extends JpaRepository<SupportMessage,Long>{
    List<SupportMessage> findByUserIdOrderByCreatedAtDesc(Integer userId);
    long countByEmailIgnoreCaseAndCreatedAtAfter(String email,Instant limit);
}
