package com.wrinklewars.services;

import com.wrinklewars.repositories.*;
import java.util.*;
import org.springframework.data.domain.*;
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
}
