package com.wrinklewars.services;

import com.wrinklewars.security.SessionIdentityService;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aggregates administrative dashboard counters and time-series activity data.
 */
@Service
public class BackofficeStatisticsService {
    private final EntityManager em;
    private final SessionIdentityService sessions;
    private final BackofficeQueryService existing;
    public BackofficeStatisticsService(EntityManager em, SessionIdentityService sessions, BackofficeQueryService existing) {
        this.em=em; this.sessions=sessions; this.existing=existing;
    }
    private long count(String jpql) { return em.createQuery(jpql,Long.class).getSingleResult(); }
    private long countBetween(String jpql,Instant from,Instant to) {
        return em.createQuery(jpql,Long.class).setParameter("windowStart",from).setParameter("windowEnd",to).getSingleResult();
    }
    private Map<String,Long> day(LocalDate date) {
        Instant from=date.atStartOfDay(EconomyService.ROMA).toInstant(), to=date.plusDays(1).atStartOfDay(EconomyService.ROMA).toInstant();
        return Map.of("newUsers",countBetween("select count(u) from UserAccount u where u.deletedAt is null and u.createdAt >= :windowStart and u.createdAt < :windowEnd",from,to),
            "battles",countBetween("select count(c) from Challenge c where c.status = 'COMPLETED' and c.completedAt >= :windowStart and c.completedAt < :windowEnd",from,to),
            "paidPacks",countBetween("select count(p) from PackPurchase p where p.creditsSpent > 0 and p.purchasedAt >= :windowStart and p.purchasedAt < :windowEnd",from,to));
    }
    @Transactional(readOnly=true)
    public Map<String,Object> dashboard() { return dashboard(7); }
    @Transactional(readOnly=true)
    public Map<String,Object> dashboard(int period) {
        if(!Set.of(7,14,30).contains(period))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Periodo consentito: 7, 14 o 30 giorni");
        LocalDate today=LocalDate.now(EconomyService.ROMA);
        var result=new LinkedHashMap<String,Object>(existing.dashboard());
        result.put("onlineUsers",sessions.onlineCount());
        result.put("activeUsers",count("select count(u) from UserAccount u where u.active = true and u.deletedAt is null"));
        result.put("runningBattles",count("select count(b) from ActiveBattle b"));
        var days=new ArrayList<Map<String,Object>>();
        for(int i=period-1;i>=0;i--) { LocalDate date=today.minusDays(i); var row=new LinkedHashMap<String,Object>(day(date)); row.put("date",date.toString()); days.add(row); }
        result.put("days",days); result.put("newUsersToday",days.getLast().get("newUsers")); result.put("battlesToday",days.getLast().get("battles")); result.put("paidPacksToday",days.getLast().get("paidPacks"));
        return result;
    }
}
