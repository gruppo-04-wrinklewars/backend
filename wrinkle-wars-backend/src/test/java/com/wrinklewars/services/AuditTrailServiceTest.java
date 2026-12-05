package com.wrinklewars.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.BackofficeAuditLog;
import com.wrinklewars.repositories.BackofficeAuditLogRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Checks audit before/after changes and exclusion of password fields. */
class AuditTrailServiceTest {
 @Test void storesBeforeAfterAndDiffButNotPasswords() throws Exception{
   BackofficeAuditLogRepository repo=mock(BackofficeAuditLogRepository.class);
   AuditTrailService service=new AuditTrailService(repo,new ObjectMapper());
   service.record(4,"UPDATE","users","7",
       Map.of("name","Prima","email","old@example.com","passwordHash","secret"),
       Map.of("name","Dopo","email","new@example.com","passwordHash","othersecret"));
   ArgumentCaptor<BackofficeAuditLog> captor=ArgumentCaptor.forClass(BackofficeAuditLog.class);
   verify(repo).save(captor.capture());
   var data=new ObjectMapper().readTree(captor.getValue().getDetails());
   assertEquals("Prima",data.path("before").path("name").asText());
   assertEquals("Dopo",data.path("after").path("name").asText());
   assertEquals("old@example.com",data.path("changes").path("email").path("before").asText());
   assertFalse(data.path("before").has("passwordHash"));
   assertFalse(data.path("after").has("passwordHash"));
 }
}
