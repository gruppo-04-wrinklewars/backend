package com.wrinklewars.controllers;
import com.wrinklewars.security.*;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/backoffice")
public class BackofficeController {
 private final BackofficeAuthorizationService access;
 private final BackofficeArchiveService archive;
 private final SupportMessageRepository tickets;
 private final TicketReplyRepository replies;
 private final AuditTrailService auditTrail;
 public BackofficeController(BackofficeAuthorizationService access,BackofficeArchiveService archive,
   SupportMessageRepository tickets,TicketReplyRepository replies,AuditTrailService auditTrail){
  this.access=access;this.archive=archive;this.tickets=tickets;this.replies=replies;this.auditTrail=auditTrail;
 }
 private Map<String,Object> ticketSnapshot(SupportMessage ticket) {
   Map<String,Object> record=new LinkedHashMap<>();
   record.put("id",ticket.getId());
   record.put("type",ticket.getType());
   record.put("subject",ticket.getSubject());
   record.put("message",ticket.getMessage());
   record.put("email",ticket.getEmail());
   record.put("status",ticket.getStatus());
   record.put("createdAt",ticket.getCreatedAt()==null?null:ticket.getCreatedAt().toString());
   return record;
 }
 @GetMapping("/tickets") public List<Map<String,Object>> tickets(HttpServletRequest req){access.require(req);
  return tickets.findAll(PageRequest.of(0,250,org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Order.desc("createdAt"),org.springframework.data.domain.Sort.Order.desc("id")))).stream().map(this::ticketItem).toList();
 }
 @GetMapping("/tickets/page") public Map<String,Object> ticketPage(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size,HttpServletRequest req){
  access.require(req);var result=tickets.findAll(BackofficeQueryService.page(page,size,org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Order.desc("createdAt"),org.springframework.data.domain.Sort.Order.desc("id"))));
  return Map.of("items",result.getContent().stream().map(this::ticketItem).toList(),"page",result.getNumber(),"size",result.getSize(),"total",result.getTotalElements(),"totalPages",result.getTotalPages());
 }
 private Map<String,Object> ticketItem(SupportMessage m){return Map.<String,Object>of("id",m.getId(),"type",m.getType(),"subject",m.getSubject(),
   "message",m.getMessage(),"status",m.getStatus(),"email",m.getEmail(),"createdAt",m.getCreatedAt(),
   "replies",replies.findByTicketIdOrderByCreatedAtAsc(m.getId()).stream().map(r->Map.of("id",r.getId(),
       "authorId",r.getAuthorId(),"text",r.getText(),"createdAt",r.getCreatedAt())).toList());
 }
 @PostMapping("/tickets/{id}/reply") @Transactional public Map<String,Object> reply(@PathVariable Long id,
    @RequestBody Map<String,String> data,HttpServletRequest req){UserAccount user=access.require(req);
    var ticket=tickets.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Ticket sconosciuto"));
    archive.requireUserScope(user.getId(),ticket.getUserId());
    String text=String.valueOf(data.getOrDefault("message","")).strip();
    if(text.length()<2||text.length()>8000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Risposta da 2 a 8000 caratteri");
    Map<String,Object> before=ticketSnapshot(ticket);
    TicketReply r=replies.save(new TicketReply(id,user.getId(),text));ticket.setStatus("IN_PROGRESS");tickets.save(ticket);
    Map<String,Object> after=ticketSnapshot(ticket);
    after.put("newReplyId",r.getId());after.put("newReplyAuthorId",user.getId());after.put("newReplyText",text);
    auditTrail.record(user.getId(),"REPLY","support_messages",String.valueOf(id),before,after);
    return Map.of("id",r.getId(),"status",ticket.getStatus());
 }
 @PatchMapping("/tickets/{id}/status") @Transactional public Map<String,Object> status(@PathVariable Long id,
    @RequestBody Map<String,String> data,HttpServletRequest req){UserAccount user=access.require(req);
    String status=data.getOrDefault("status","");
    if(!Set.of("OPENED","IN_PROGRESS","RESOLVED","CLOSED").contains(status))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Stato ticket non valido");
    var ticket=tickets.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Ticket sconosciuto"));
    archive.requireUserScope(user.getId(),ticket.getUserId());
    Map<String,Object> before=ticketSnapshot(ticket);
    ticket.setStatus(status);tickets.save(ticket);
    auditTrail.record(user.getId(),"UPDATE","support_messages",String.valueOf(id),before,ticketSnapshot(ticket));
    return Map.of("id",id,"status",status);
 }
}
