package com.wrinklewars.repositories;
import com.wrinklewars.entities.TicketReply;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface TicketReplyRepository extends JpaRepository<TicketReply,Long>{
 List<TicketReply> findByTicketIdOrderByCreatedAtAsc(Long ticketId);
}
