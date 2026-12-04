package com.wrinklewars.entities;
import jakarta.persistence.*;
import java.time.Instant;
/**
 * Stores a reply associated with a support request.
 */
@Entity @Table(name="ticket_replies",indexes=@Index(name="idx_replies_ticket_date",columnList="ticket_id,created_at"))
@org.hibernate.annotations.Check(constraints="btrim(text) <> ''")
public class TicketReply {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="ticket_id",nullable=false) private Long ticketId;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="ticket_id",insertable=false,updatable=false,
   foreignKey=@ForeignKey(name = "fk_ticket_replies_ticket_id")) private SupportMessage ticket;
 @Column(name="author_id",nullable=false) private Integer authorId;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="author_id",insertable=false,updatable=false,
   foreignKey=@ForeignKey(name = "fk_ticket_replies_author_id")) private UserAccount author;
 @Column(nullable=false,columnDefinition="text") private String text;
 @Column(nullable=false) private Instant createdAt;
 protected TicketReply(){}
 public TicketReply(Long ticket,Integer author,String body){ticketId=ticket;authorId=author;text=body;createdAt=Instant.now();}
 public Long getId(){return id;}
 public Long getTicketId(){return ticketId;}
 public Integer getAuthorId(){return authorId;}
 public String getText(){return text;}
 public Instant getCreatedAt(){return createdAt;}
}
