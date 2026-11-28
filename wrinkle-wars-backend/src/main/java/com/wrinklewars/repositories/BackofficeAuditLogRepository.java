package com.wrinklewars.repositories;
import com.wrinklewars.entities.BackofficeAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import java.util.List;
public interface BackofficeAuditLogRepository extends JpaRepository<BackofficeAuditLog,Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<BackofficeAuditLog>{
 List<BackofficeAuditLog> findByOrderByOperatedAtDesc(Pageable pageable);
}
