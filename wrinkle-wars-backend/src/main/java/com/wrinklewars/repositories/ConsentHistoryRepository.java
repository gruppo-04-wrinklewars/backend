package com.wrinklewars.repositories;
import com.wrinklewars.entities.ConsentHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
/**
 * Provides Spring Data persistence operations for consent history records, including the queries declared below.
 */
public interface ConsentHistoryRepository extends JpaRepository<ConsentHistory,Long>{
    List<ConsentHistory> findByUserIdOrderByRecordedAtDesc(Integer userId);
}
