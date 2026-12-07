package com.wrinklewars.controllers;
import com.wrinklewars.security.*;
import static com.wrinklewars.dto.BackofficeApiContracts.*;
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
 @GetMapping("/me") public BackofficeMe me(HttpServletRequest req){UserAccount u=access.require(req);
  return new BackofficeMe(u.getId(),access.role(u),u.getUsername());}
 @GetMapping("/dashboard") public BackofficeDashboard dashboard(@RequestParam(defaultValue="7") int days,HttpServletRequest req){access.require(req);return BackofficeDashboard.from(statistics.dashboard(days));}
 @GetMapping("/tables") public List<ArchiveTable> tables(HttpServletRequest req){access.require(req);return archive.tables().stream().map(ArchiveTable::from).toList();}
 @GetMapping("/data/{table}") public ArchivePage rows(@PathVariable String table,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size,@RequestParam Map<String,String> parameters,HttpServletRequest req){
  var filters=new LinkedHashMap<>(parameters);filters.remove("page");filters.remove("size");
  return ArchivePage.from(archive.list(table,page,size,access.require(req).getId(),filters));}
 @PostMapping("/data/{table}") public void create(@PathVariable String table,@RequestBody Map<String,Object> body,HttpServletRequest req){
  archive.create(table,body,access.require(req).getId());}
 @PutMapping("/data/{table}/{id}") public void edit(@PathVariable String table,@PathVariable String id,
    @RequestBody Map<String,Object> body,HttpServletRequest req){archive.update(table,id,body,access.require(req).getId());}
 @DeleteMapping("/data/{table}/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void remove(@PathVariable String table,@PathVariable String id,HttpServletRequest req){
  archive.delete(table,id,access.require(req).getId());}
 @PutMapping("/users/{id}/role") public AccountMutation role(@PathVariable int id,@RequestBody RoleRequest data,HttpServletRequest req){return AccountMutation.from(management.role(access.require(req).getId(),id,data.values()));}
 @PutMapping("/users/{id}/credits") public CreditMutation credits(@PathVariable int id,@RequestBody CreditRequest data,HttpServletRequest req){return CreditMutation.from(management.credits(access.require(req).getId(),id,data.values()));}
 @PutMapping("/users/{id}/active") public AccountMutation active(@PathVariable int id,@RequestBody AccountStateRequest data,HttpServletRequest req){return AccountMutation.from(management.accountState(access.require(req).getId(),id,data.values()));}
 @DeleteMapping("/users/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void erase(@PathVariable int id,HttpServletRequest req){management.deleteAccount(access.require(req).getId(),id);}
 @PostMapping("/users/{id}/gift") @ResponseStatus(HttpStatus.NO_CONTENT) public void gift(@PathVariable int id,@RequestBody GiftRequest data,HttpServletRequest req){management.gift(access.require(req).getId(),id,data.values());}
 @PostMapping("/catalog/{kind}") public CardCreated addCard(@PathVariable String kind,@RequestBody CardCreateRequest data,HttpServletRequest req){return CardCreated.from(kind,management.createCard(access.require(req).getId(),kind,data.values()));}
 @PutMapping("/catalog/{kind}/{id}") public CardEdited editCard(@PathVariable String kind,@PathVariable int id,@RequestBody CardEditRequest data,HttpServletRequest req){return CardEdited.from(kind,management.cardEdit(access.require(req).getId(),kind,id,data.values()));}
 @PostMapping("/packs") public PackCreated addPack(@RequestBody PackCreateRequest data,HttpServletRequest req){return PackCreated.from(management.createPack(access.require(req).getId(),data.values()));}
 @PutMapping("/packs/{id}") public PackEdited editPack(@PathVariable int id,@RequestBody PackEditRequest data,HttpServletRequest req){return PackEdited.from(management.packEdit(access.require(req).getId(),id,data.values()));}
 @PutMapping(value="/catalog/{kind}/{id}/image",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.NO_CONTENT)
 public void uploadCardImage(@PathVariable String kind,@PathVariable int id,@RequestPart("image") org.springframework.web.multipart.MultipartFile image,HttpServletRequest req){management.cardImage(access.require(req).getId(),kind,id,image);}
 @DeleteMapping("/catalog/{kind}/{id}/image") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void deleteCardImage(@PathVariable String kind,@PathVariable int id,HttpServletRequest req){management.deleteCardImage(access.require(req).getId(),kind,id);}
 @PutMapping(value="/packs/{id}/image",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.NO_CONTENT)
 public void uploadPackImage(@PathVariable int id,@RequestPart("image") org.springframework.web.multipart.MultipartFile image,HttpServletRequest req){management.packImage(access.require(req).getId(),id,image);}
 @DeleteMapping("/packs/{id}/image") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void deletePackImage(@PathVariable int id,HttpServletRequest req){management.deletePackImage(access.require(req).getId(),id);}
 @PostMapping("/publications") public PublicationMutation publication(@RequestBody PublicationRequest body,HttpServletRequest req){return PublicationMutation.from(management.publication(access.require(req).getId(),null,body.values()));}
 @PutMapping("/publications/{id}") public PublicationMutation publicationEdit(@PathVariable int id,@RequestBody PublicationRequest body,HttpServletRequest req){return PublicationMutation.from(management.publication(access.require(req).getId(),id,body.values()));}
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
 @GetMapping("/tickets") public List<BackofficeTicket> tickets(HttpServletRequest req){access.require(req);
  return tickets.findAll(PageRequest.of(0,250,org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Order.desc("createdAt"),org.springframework.data.domain.Sort.Order.desc("id")))).stream().map(this::ticketItem).toList();
 }
 @GetMapping("/tickets/page") public BackofficeTicketPage ticketPage(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size,HttpServletRequest req){
  access.require(req);var result=tickets.findAll(BackofficeQueryService.page(page,size,org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Order.desc("createdAt"),org.springframework.data.domain.Sort.Order.desc("id"))));
  return new BackofficeTicketPage(result.getContent().stream().map(this::ticketItem).toList(),result.getNumber(),result.getSize(),result.getTotalElements(),result.getTotalPages());
 }
 private BackofficeTicket ticketItem(SupportMessage m){return new BackofficeTicket(m.getId(),m.getType(),m.getSubject(),
   m.getMessage(),m.getStatus(),m.getEmail(),m.getCreatedAt(),
   replies.findByTicketIdOrderByCreatedAtAsc(m.getId()).stream().map(r->new BackofficeTicketReply(r.getId(),r.getAuthorId(),r.getText(),r.getCreatedAt())).toList());
 }
 /** Replies as the authenticated staff member after checking ticket ownership scope. */
 @io.swagger.v3.oas.annotations.Operation(summary="Reply to support ticket",description="Staff with completed setup, CSRF and ticket owner scope. Body accepts only message as a JSON string; unknown fields or invalid types return 400. The server determines the author and records the audit event.")
 @PostMapping("/tickets/{id}/reply") @Transactional public TicketMutation reply(@PathVariable Long id,
    @RequestBody TicketReplyRequest data,HttpServletRequest req){UserAccount user=access.require(req);
    var ticket=tickets.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Ticket sconosciuto"));
    archive.requireUserScope(user.getId(),ticket.getUserId());
    String text=Objects.toString(data.message(),"").strip();
    if(text.length()<2||text.length()>8000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Risposta da 2 a 8000 caratteri");
    Map<String,Object> before=ticketSnapshot(ticket);
    TicketReply r=replies.save(new TicketReply(id,user.getId(),text));ticket.setStatus("IN_PROGRESS");tickets.save(ticket);
    Map<String,Object> after=ticketSnapshot(ticket);
    after.put("newReplyId",r.getId());after.put("newReplyAuthorId",user.getId());after.put("newReplyText",text);
    auditTrail.record(user.getId(),"REPLY","support_messages",String.valueOf(id),before,after);
    return new TicketMutation(r.getId(),ticket.getStatus());
 }
 /** Updates the ticket status without accepting client-supplied identity or audit fields. */
 @io.swagger.v3.oas.annotations.Operation(summary="Update support ticket status",description="Staff with completed setup, CSRF and ticket owner scope. Body accepts only status as a JSON string: OPENED, IN_PROGRESS, RESOLVED or CLOSED. Invalid values or unknown fields return 400.")
 @PatchMapping("/tickets/{id}/status") @Transactional public TicketMutation status(@PathVariable Long id,
    @RequestBody TicketStatusRequest data,HttpServletRequest req){UserAccount user=access.require(req);
    String status=Objects.toString(data.status(),"");
    if(!Set.of("OPENED","IN_PROGRESS","RESOLVED","CLOSED").contains(status))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Stato ticket non valido");
    var ticket=tickets.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Ticket sconosciuto"));
    archive.requireUserScope(user.getId(),ticket.getUserId());
    Map<String,Object> before=ticketSnapshot(ticket);
    ticket.setStatus(status);tickets.save(ticket);
    auditTrail.record(user.getId(),"UPDATE","support_messages",String.valueOf(id),before,ticketSnapshot(ticket));
    return new TicketMutation(id,status);
 }
 @GetMapping("/audit") public List<AuditItem> audit(
    @RequestParam(defaultValue="0") int page,HttpServletRequest req){access.require(req);
  return audit.findByOrderByOperatedAtDesc(PageRequest.of(Math.max(0,Math.min(10000,page)),50)).stream().map(a->new AuditItem(a.getId(),a.getOperatorId(),a.getOperation(),a.getTableName(),
    a.getRecordId(),Objects.toString(a.getDetails(),""),a.getOperatedAt())).toList();
 }
 @GetMapping("/audit/page") public AuditPage auditPage(
    @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="50") int size,
    @RequestParam(required=false) Integer actor,@RequestParam(required=false) String action,
    @RequestParam(required=false) String table,@RequestParam(required=false) String record,
    @RequestParam(required=false) java.time.Instant from,@RequestParam(required=false) java.time.Instant to,HttpServletRequest req){
  access.require(req);return AuditPage.from(queries.audit(new BackofficeQueryService.AuditFilter(actor,action,table,record,from,to),page,size));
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
