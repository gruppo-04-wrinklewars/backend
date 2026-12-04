package com.wrinklewars.repositories;
import com.wrinklewars.entities.TicketReply;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
/**
 * Provides Spring Data persistence operations for ticket reply records, including the queries declared below.
 */
public interface TicketReplyRepository extends JpaRepository<TicketReply,Long>{
 List<TicketReply> findByTicketIdOrderByCreatedAtAsc(Long ticketId);
}
