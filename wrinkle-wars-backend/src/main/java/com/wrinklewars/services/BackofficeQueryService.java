package com.wrinklewars.services;

import com.wrinklewars.entities.BackofficeAuditLog;
import com.wrinklewars.repositories.*;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Database-side paging and filtering for authorized backoffice reads. */
@Service
public class BackofficeQueryService {
    private final BackofficeAuditLogRepository audit;
    private final UserAccountRepository users;
    private final CardInstanceRepository cards;
    private final PackPurchaseRepository packs;
    private final ChallengeRepository challenges;
    private final TradeRepository trades;
    private final SupportMessageRepository tickets;
    public BackofficeQueryService(BackofficeAuditLogRepository audit, UserAccountRepository users,
            CardInstanceRepository cards, PackPurchaseRepository packs, ChallengeRepository challenges,
            TradeRepository trades, SupportMessageRepository tickets) {
        this.audit=audit; this.users=users; this.cards=cards; this.packs=packs;
        this.challenges=challenges; this.trades=trades; this.tickets=tickets;
    }
    private static final Sort AUDIT_SORT=Sort.by(Sort.Order.desc("operatedAt"),Sort.Order.desc("id"));
    /**
     * Validates pagination input before constructing the requested page.
     */
    public static PageRequest page(int page,int size,Sort sort) {
        if(page<0 || size<1 || size>100 || (long)page*size>Integer.MAX_VALUE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Pagina o dimensione non valida (1–100 righe)");
        return PageRequest.of(page,size,sort);
    }
    @Transactional(readOnly=true)
    public Map<String,Long> dashboard() {
        return Map.of("users",users.count(),"cards",cards.count(),"packs",packs.count(),
            "challenges",challenges.count(),"trades",trades.count(),"tickets",tickets.count(),"audit",audit.count());
    }
    public record AuditFilter(Integer actor,String action,String table,String record,Instant from,Instant to) {
        public AuditFilter {
            if((actor!=null && actor<=0)||(from!=null && to!=null && !from.isBefore(to)))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Filtri audit non validi");
        }
        /**
         * Combines the supplied filters into a persistence query specification.
         */
        Specification<BackofficeAuditLog> specification() {
            return (root,query,cb)-> {
                List<Predicate> predicates=new ArrayList<>();
                if(actor!=null)predicates.add(cb.equal(root.get("operatorId"),actor));
                if(action!=null&&!action.isBlank())predicates.add(cb.equal(root.get("operation"),action.trim().toUpperCase(Locale.ROOT)));
                if(table!=null&&!table.isBlank())predicates.add(cb.equal(root.get("tableName"),table.trim()));
                if(record!=null&&!record.isBlank())predicates.add(cb.equal(root.get("recordId"),record.trim()));
                if(from!=null)predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("operatedAt"),from));
                if(to!=null)predicates.add(cb.lessThan(root.<Instant>get("operatedAt"),to));
                return cb.and(predicates.toArray(Predicate[]::new));
            };
        }
    }
    private static Map<String,Object> item(BackofficeAuditLog a) {
        return Map.of("id",a.getId(),"actor",a.getOperatorId(),"action",a.getOperation(),"table",a.getTableName(),
            "record",a.getRecordId(),"details",Objects.toString(a.getDetails(),""),"date",a.getOperatedAt());
    }
    @Transactional(readOnly=true)
    public Map<String,Object> audit(AuditFilter filter,int page,int size) {
        Page<BackofficeAuditLog> results=audit.findAll(filter.specification(),page(page,size,AUDIT_SORT));
        return Map.of("items",results.getContent().stream().map(BackofficeQueryService::item).toList(),
            "page",results.getNumber(),"size",results.getSize(),"total",results.getTotalElements(),"totalPages",results.getTotalPages());
    }
    /** CSV formula injection protection and RFC 4180 quoting. */
    static String cell(Object value) {
        String s=Objects.toString(value,"");
        String trimmed=s.stripLeading();
        if((!trimmed.isEmpty()&&"=+-@".indexOf(trimmed.charAt(0))>=0)||s.startsWith("\t")||s.startsWith("\r")||s.startsWith("\n"))s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    /**
     * Produces CSV data from authorized and filtered backoffice records.
     */
    @Transactional(readOnly=true)
    public String export(AuditFilter filter) {
        var results=audit.findAll(filter.specification(),PageRequest.of(0,10001,AUDIT_SORT));
        if(results.getTotalElements()>10000 || results.getNumberOfElements()>10000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Limite 10000 operazioni: restringi i filtri prima di esportare");
        StringBuilder csv=new StringBuilder("id,actor,action,table,record,date,details\r\n");
        for(var a:results) csv.append(String.join(",",cell(a.getId()),cell(a.getOperatorId()),cell(a.getOperation()),
            cell(a.getTableName()),cell(a.getRecordId()),cell(a.getOperatedAt()),cell(a.getDetails()))).append("\r\n");
        return csv.toString();
    }
}
