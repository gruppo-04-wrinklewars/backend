package com.wrinklewars.dto;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Shared bounds for array-based history pagination; page numbers are zero-based. */
public final class HistoryPage {
    public static final int DEFAULT_LIMIT=20,MAX_LIMIT=100,RECENT_LIMIT=5;
    private HistoryPage() {}
    public static PageRequest of(int page,int limit) {
        if(page<0||limit<1||limit>MAX_LIMIT||(long)page*limit>Integer.MAX_VALUE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Paginazione non valida: page >= 0, limit da 1 a 100");
        return PageRequest.of(page,limit);
    }
}
