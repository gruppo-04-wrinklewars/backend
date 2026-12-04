package com.wrinklewars.repositories;
import com.wrinklewars.entities.BackofficeAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import java.util.List;
/**
 * Provides Spring Data persistence operations for backoffice audit log records, including the queries declared below.
 */
public interface BackofficeAuditLogRepository extends JpaRepository<BackofficeAuditLog,Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<BackofficeAuditLog>{
 List<BackofficeAuditLog> findByOrderByOperatedAtDesc(Pageable pageable);
}
