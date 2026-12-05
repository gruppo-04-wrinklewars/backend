package com.wrinklewars.controllers;
import com.wrinklewars.security.BackofficeAuthorizationService;
import com.wrinklewars.services.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
/**
 * Exposes authorized CSV export of filtered backoffice records.
 */
@RestController @RequestMapping("/api/backoffice/export")
public class BackofficeExportController {
    private final BackofficeAuthorizationService access;private final BackofficeArchiveService archive;private final BackofficeStatisticsService statistics;private final AuditTrailService audit;
    public BackofficeExportController(BackofficeAuthorizationService access,BackofficeArchiveService archive,BackofficeStatisticsService statistics,AuditTrailService audit){this.access=access;this.archive=archive;this.statistics=statistics;this.audit=audit;}
    @GetMapping(value="/{table}",produces="text/csv") public ResponseEntity<String> export(@PathVariable String table,@RequestParam Map<String,String> filters,HttpServletRequest req){
        int actor=access.require(req).getId();String csv;
        if("statistics".equals(table)){
            if(!Set.of("days").containsAll(filters.keySet()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Filtri statistiche non supportati");
            int days;try{days=Integer.parseInt(filters.getOrDefault("days","7"));}catch(NumberFormatException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Periodo non valido");}
            StringBuilder b=new StringBuilder("\uFEFFdata,nuovi_iscritti,battaglie,pacchetti_pagati\r\n");
            for(Object item:(List<?>)statistics.dashboard(days).get("days")){Map<?,?> row=(Map<?,?>)item;b.append(row.get("date")).append(',').append(row.get("newUsers")).append(',').append(row.get("battles")).append(',').append(row.get("paidPacks")).append("\r\n");}csv=b.toString();
        }else csv=archive.export(table,actor,filters);
        audit.record(actor,"EXPORT",table,"csv",Map.of(),Map.of("format","CSV"));
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=wrinkle-wars-"+table+".csv").contentType(MediaType.parseMediaType("text/csv; charset=UTF-8")).cacheControl(CacheControl.noStore()).body(csv);
    }
}
