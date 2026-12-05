package com.wrinklewars.services;
import com.wrinklewars.config.MaintenanceConfiguration;
import com.wrinklewars.controllers.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
/** Checks maintenance and publication window boundaries, write restrictions and CSV formula protection. */
class BackofficeV830RulesTest {
 private final Instant start=Instant.parse("2026-01-01T10:00:00Z"),end=start.plusSeconds(60);
 @Test void maintenanceIsInclusiveAtStartAndExclusiveAtEnd(){assertFalse(MaintenanceService.active(start,end,start.minusNanos(1)));assertTrue(MaintenanceService.active(start,end,start));assertTrue(MaintenanceService.active(start,end,end.minusNanos(1)));assertFalse(MaintenanceService.active(start,end,end));assertFalse(MaintenanceService.active(null,null,start));}
 @Test void announcementsRespectWindow(){assertEquals("PROGRAMMATO",PublicationWindow.status(start,end,start.minusSeconds(1)));assertTrue(PublicationWindow.visible(start,end,start));assertFalse(PublicationWindow.visible(start,end,end));assertTrue(PublicationWindow.visible(null,null,end));assertTrue(PublicationWindow.visible(start,null,end));}
 @Test void invalidScheduleRejected(){assertThrows(ResponseStatusException.class,()->PublicationWindow.validate(start,start,start));assertThrows(ResponseStatusException.class,()->PublicationWindow.validate(start,start.minusSeconds(1),start));assertThrows(ResponseStatusException.class,()->PublicationWindow.parse("2026-01-01 10:00"));assertNull(PublicationWindow.parse(null));assertEquals(start,PublicationWindow.parse(start.toString()));}
 @Test void maintenancePolicyBlocksWritesButAllowsConsultationAndCancellation(){assertTrue(MaintenanceConfiguration.blocked(ShopController.class,"POST","buy"));assertTrue(MaintenanceConfiguration.blocked(ShopController.class,"POST","buyLegacy"));assertTrue(MaintenanceConfiguration.blocked(ShopController.class,"POST","open"));assertTrue(MaintenanceConfiguration.blocked(GameController.class,"DELETE","delete"));assertTrue(MaintenanceConfiguration.blocked(SocialController.class,"POST","accept"));assertTrue(MaintenanceConfiguration.blocked(SocialController.class,"POST","counterTrade"));assertFalse(MaintenanceConfiguration.blocked(GameController.class,"POST","validate"));assertFalse(MaintenanceConfiguration.blocked(SocialController.class,"POST","decline"));assertFalse(MaintenanceConfiguration.blocked(SocialController.class,"POST","cancelTrade"));assertFalse(MaintenanceConfiguration.blocked(SocialController.class,"GET","progress"));assertFalse(MaintenanceConfiguration.blocked(AuthenticationController.class,"POST","login"));assertFalse(MaintenanceConfiguration.blocked(BackofficeController.class,"PUT","credits"));}
 @Test void csvEscapesQuotesAndFormulaPrefixes(){assertEquals("\"a,\"\"b\"\"\"",BackofficeQueryService.cell("a,\"b\""));for(String input:new String[]{"=1+1"," +SUM(A1)","@test","-1","\ttext","\rtext"})assertTrue(BackofficeQueryService.cell(input).startsWith("\"'"));assertEquals("\"\"",BackofficeQueryService.cell(null));}
}
