package com.wrinklewars.services;

import com.wrinklewars.entities.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

/** Checks protected fields, page bounds and safe CSV escaping. */
class BackofficeSafetyTest {
    @Test void economicFieldsAreNotEditable() {
        for(String field:java.util.List.of("creditBalance","dailyStreak","lastLoginAt","createdAt","updatedAt","deletedAt","deactivatedAt"))
            assertTrue(BackofficeArchiveService.protectedField(UserAccount.class,field),field);
        assertTrue(BackofficeArchiveService.protectedField(UserAccount.class,"name"));
        assertTrue(BackofficeArchiveService.protectedField(CardCatalog.class,"cardTypeId"));
    }
    @Test void pageBoundsAreValidated() {
        assertThrows(ResponseStatusException.class,()->BackofficeQueryService.page(-1,30,Sort.unsorted()));
        assertThrows(ResponseStatusException.class,()->BackofficeQueryService.page(0,101,Sort.unsorted()));
        assertThrows(ResponseStatusException.class,()->BackofficeQueryService.page(Integer.MAX_VALUE,100,Sort.unsorted()));
        assertEquals(30,BackofficeQueryService.page(2,30,Sort.unsorted()).getPageSize());
    }
    @Test void csvEscapesQuotesAndFormulaCells() {
        assertEquals("\"a,\"\"b\"\"\"",BackofficeQueryService.cell("a,\"b\""));
        assertEquals("\"'=1+1\"",BackofficeQueryService.cell("=1+1"));
        assertEquals("\"'  @SUM(A1)\"",BackofficeQueryService.cell("  @SUM(A1)"));
        assertEquals("\"\"",BackofficeQueryService.cell(null));
    }
}
