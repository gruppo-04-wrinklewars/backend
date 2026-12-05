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

/**
 * Exposes administrative operations and delegates authorization, validation and auditing to the backoffice services.
 */
@RestController @RequestMapping("/api/backoffice")
public class BackofficeController {
 private final BackofficeAuthorizationService access;
 private final BackofficeManagementService management;
 private final BackofficeArchiveService archive;
 private final SupportMessageRepository tickets;
 private final TicketReplyRepository replies;
 private final BackofficeAuditLogRepository audit;
 private final AuditTrailService auditTrail;
 private final BackofficeQueryService queries;
 private final BackofficeStatisticsService statistics;
 public BackofficeController(BackofficeAuthorizationService access,BackofficeArchiveService archive,
   SupportMessageRepository tickets,TicketReplyRepository replies,BackofficeAuditLogRepository audit,
    AuditTrailService auditTrail,BackofficeQueryService queries,BackofficeManagementService management,BackofficeStatisticsService statistics){
  this.statistics=statistics;
  this.management=management;
  this.access=access;this.archive=archive;this.tickets=tickets;this.replies=replies;this.audit=audit;this.auditTrail=auditTrail;this.queries=queries;
 }
 @GetMapping("/me") public Map<String,Object> me(HttpServletRequest req){UserAccount u=access.require(req);
  return Map.of("id",u.getId(),"role",access.role(u),"username",u.getUsername());}
 @GetMapping("/dashboard") public Map<String,Object> dashboard(@RequestParam(defaultValue="7") int days,HttpServletRequest req){access.require(req);return statistics.dashboard(days);}
 @GetMapping("/tables") public List<Map<String,Object>> tables(HttpServletRequest req){access.require(req);return archive.tables();}
 @GetMapping("/data/{table}") public Map<String,Object> rows(@PathVariable String table,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size,@RequestParam Map<String,String> parameters,HttpServletRequest req){
  var filters=new LinkedHashMap<>(parameters);filters.remove("page");filters.remove("size");
  return archive.list(table,page,size,access.require(req).getId(),filters);}
 @PostMapping("/data/{table}") public Map<String,Object> create(@PathVariable String table,@RequestBody Map<String,Object> body,HttpServletRequest req){
  return archive.create(table,body,access.require(req).getId());}
 @PutMapping("/data/{table}/{id}") public Map<String,Object> edit(@PathVariable String table,@PathVariable String id,
    @RequestBody Map<String,Object> body,HttpServletRequest req){return archive.update(table,id,body,access.require(req).getId());}
 @DeleteMapping("/data/{table}/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void remove(@PathVariable String table,@PathVariable String id,HttpServletRequest req){
  archive.delete(table,id,access.require(req).getId());}
 @PutMapping("/users/{id}/role") public Map<String,Object> role(@PathVariable int id,@RequestBody Map<String,Object> data,HttpServletRequest req){return management.role(access.require(req).getId(),id,data);}
 @PutMapping("/users/{id}/credits") public Map<String,Object> credits(@PathVariable int id,@RequestBody Map<String,Object> data,HttpServletRequest req){return management.credits(access.require(req).getId(),id,data);}
 @PutMapping("/users/{id}/active") public Map<String,Object> active(@PathVariable int id,@RequestBody Map<String,Object> data,HttpServletRequest req){return management.accountState(access.require(req).getId(),id,data);}
 @DeleteMapping("/users/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void erase(@PathVariable int id,HttpServletRequest req){management.deleteAccount(access.require(req).getId(),id);}
 @PostMapping("/users/{id}/gift") @ResponseStatus(HttpStatus.NO_CONTENT) public void gift(@PathVariable int id,@RequestBody Map<String,Object> data,HttpServletRequest req){management.gift(access.require(req).getId(),id,data);}
 @PostMapping("/catalog/{kind}") public Map<String,Object> addCard(@PathVariable String kind,@RequestBody Map<String,Object> data,HttpServletRequest req){return management.createCard(access.require(req).getId(),kind,data);}
 @PutMapping("/catalog/{kind}/{id}") public Map<String,Object> editCard(@PathVariable String kind,@PathVariable int id,@RequestBody Map<String,Object> data,HttpServletRequest req){return management.cardEdit(access.require(req).getId(),kind,id,data);}
 @PostMapping("/packs") public Map<String,Object> addPack(@RequestBody Map<String,Object> data,HttpServletRequest req){return management.createPack(access.require(req).getId(),data);}
 @PutMapping("/packs/{id}") public Map<String,Object> editPack(@PathVariable int id,@RequestBody Map<String,Object> data,HttpServletRequest req){return management.packEdit(access.require(req).getId(),id,data);}
 @PostMapping("/publications") public Map<String,Object> publication(@RequestBody Map<String,Object> body,HttpServletRequest req){return management.publication(access.require(req).getId(),null,body);}
 @PutMapping("/publications/{id}") public Map<String,Object> publicationEdit(@PathVariable int id,@RequestBody Map<String,Object> body,HttpServletRequest req){return management.publication(access.require(req).getId(),id,body);}
 @DeleteMapping("/publications/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void withdraw(@PathVariable int id,HttpServletRequest req){management.withdrawPublication(access.require(req).getId(),id);}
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
 @GetMapping("/audit") public List<Map<String,Object>> audit(
    @RequestParam(defaultValue="0") int page,HttpServletRequest req){access.require(req);
  return audit.findByOrderByOperatedAtDesc(PageRequest.of(Math.max(0,Math.min(10000,page)),50)).stream().map(a->Map.<String,Object>of(
    "id",a.getId(),"actor",a.getOperatorId(),"action",a.getOperation(),"table",a.getTableName(),
    "record",a.getRecordId(),"details",a.getDetails()==null?"":a.getDetails(),"date",a.getOperatedAt())).toList();
 }
 @GetMapping("/audit/page") public Map<String,Object> auditPage(
    @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="50") int size,
    @RequestParam(required=false) Integer actor,@RequestParam(required=false) String action,
    @RequestParam(required=false) String table,@RequestParam(required=false) String record,
    @RequestParam(required=false) java.time.Instant from,@RequestParam(required=false) java.time.Instant to,HttpServletRequest req){
  access.require(req);return queries.audit(new BackofficeQueryService.AuditFilter(actor,action,table,record,from,to),page,size);
 }
 @GetMapping(value="/audit/export",produces="text/csv") public ResponseEntity<String> auditExport(
    @RequestParam(required=false) Integer actor,@RequestParam(required=false) String action,
    @RequestParam(required=false) String table,@RequestParam(required=false) String record,
    @RequestParam(required=false) java.time.Instant from,@RequestParam(required=false) java.time.Instant to,HttpServletRequest req){
  access.require(req);
  return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=wrinkle-wars-audit.csv")
      .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8")).cacheControl(CacheControl.noStore())
      .body(queries.export(new BackofficeQueryService.AuditFilter(actor,action,table,record,from,to)));
 }
}
