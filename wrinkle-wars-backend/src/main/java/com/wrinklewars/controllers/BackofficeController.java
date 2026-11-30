package com.wrinklewars.controllers;
import com.wrinklewars.security.BackofficeAuthorizationService;
import com.wrinklewars.repositories.BackofficeAuditLogRepository;
import com.wrinklewars.services.BackofficeQueryService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/backoffice")
public class BackofficeController {
 private final BackofficeAuthorizationService access;
 private final BackofficeAuditLogRepository audit;
 private final BackofficeQueryService queries;
 public BackofficeController(BackofficeAuthorizationService access,BackofficeAuditLogRepository audit,BackofficeQueryService queries){
  this.access=access;this.audit=audit;this.queries=queries;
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
