package com.wrinklewars;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.repositories.RoleRepository;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.BackofficeArchiveService;
import com.wrinklewars.services.PasswordResetMailer;
import com.wrinklewars.services.PasswordResetService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises recovery tokens, mocked delivery, account eligibility, CSRF, session revocation and concurrent token consumption on PostgreSQL. */
@SpringBootTest @ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST", matches="true")
class PasswordResetPostgresTest {
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired PasswordResetService resets;
    @Autowired BackofficeArchiveService archive;
    @Autowired WebApplicationContext context;
    @MockitoBean PasswordResetMailer mailer;
    private final List<Integer> ids = new ArrayList<>();
    private MockMvc mvc;
    @BeforeEach void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
    @AfterEach void cleanup() { for (Integer id : ids) users.deleteById(id); }
    private UserAccount player() {
        String key = "reset_" + UUID.randomUUID().toString().replace("-", "");
        UserAccount u = users.saveAndFlush(new UserAccount(key, key+"@example.org", encoder.encode("BeforeReset123!"), roles.findByNameIgnoreCase("USER").orElseThrow().getId()));
        ids.add(u.getId()); return u;
    }
    private String payload(String email) { return "{\"email\":\""+email+"\"}"; }
    private String resetPayload(String token) { return "{\"token\":\""+token+"\",\"newPassword\":\"AfterReset123!\"}"; }
    private void assertInvalid(String token) {
        var ex = assertThrows(ResponseStatusException.class, () -> resets.reset(token,"AfterReset123!"));
        assertEquals(HttpStatus.BAD_REQUEST,ex.getStatusCode());
    }
    private String hash(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));
    }
    @Test void emailRequestIsGenericAndDeliveryIsMocked() throws Exception {
        UserAccount u = player(); when(mailer.configured()).thenReturn(true);
        var unknown = mvc.perform(post("/api/auth/forgot-password").with(csrf()).contentType("application/json").content(payload("unknown-"+UUID.randomUUID()+"@example.org")))
            .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        var known = mvc.perform(post("/api/auth/forgot-password").with(csrf()).contentType("application/json").content(payload(u.getEmail())))
            .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        assertEquals(unknown,known);
        var delivered = ArgumentCaptor.forClass(PasswordResetService.Delivery.class);
        verify(mailer, timeout(5000).times(1)).send(delivered.capture());
        assertEquals(u.getEmail(), delivered.getValue().email());
        assertEquals(43, delivered.getValue().token().length());
        assertEquals(u.getUsername(), delivered.getValue().nickname());
        UserAccount saved=users.findById(u.getId()).orElseThrow();
        assertTrue(saved.matchesPasswordReset(hash(delivered.getValue().token()), Instant.now()));
        assertFalse(archive.row(saved).containsKey("passwordResetTokenHash"));
        assertFalse(archive.row(saved).containsKey("passwordResetExpiresAt"));
    }
    @Test void requestsRequireCsrfAndDisabledProviderReturns503() throws Exception {
        when(mailer.configured()).thenReturn(false);
        mvc.perform(post("/api/auth/forgot-password").contentType("application/json").content(payload("test@example.org"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/forgot-password").with(csrf()).contentType("application/json").content(payload("test@example.org"))).andExpect(status().isServiceUnavailable());
        mvc.perform(post("/api/auth/reset-password").contentType("application/json").content(resetPayload("A".repeat(43)))).andExpect(status().isForbidden());
    }
    @Test void validResetRevokesOldSessionAndCannotBeReused() throws Exception {
        UserAccount u = player();
        MockHttpSession old = new MockHttpSession(); old.setAttribute(SessionIdentityService.KEY,u.getId()); old.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));
        String token = resets.issue(u.getEmail()).orElseThrow().token();
        mvc.perform(post("/api/auth/reset-password").with(csrf()).contentType("application/json").content(resetPayload(token))).andExpect(status().isNoContent());
        var saved=users.findById(u.getId()).orElseThrow();
        assertTrue(encoder.matches("AfterReset123!",saved.getPasswordHash()));
        assertFalse(encoder.matches("BeforeReset123!",saved.getPasswordHash()));
        mvc.perform(get("/api/auth/me").session(old)).andExpect(status().isUnauthorized());
        assertInvalid(token);
    }
    @Test void wrongAndExpiredTokensFail() throws Exception {
        UserAccount u=player(); assertInvalid("A".repeat(43));
        String expired="B".repeat(43); u.issuePasswordReset(hash(expired),Instant.now().minusSeconds(1)); users.saveAndFlush(u);
        assertInvalid(expired);
    }
    @Test void cooldownAndNewTokenInvalidatePreviousToken() throws Exception {
        UserAccount u=player(); String previous=resets.issue(u.getEmail()).orElseThrow().token();
        assertTrue(resets.issue(u.getEmail()).isEmpty());
        u=users.findById(u.getId()).orElseThrow(); u.issuePasswordReset(hash(previous),Instant.now().plusSeconds(800)); users.saveAndFlush(u);
        String next=resets.issue(u.getEmail()).orElseThrow().token(); assertNotEquals(previous,next); assertInvalid(previous); resets.reset(next,"AfterReset123!");
    }
    @Test void unavailableAccountsDoNotReceiveTokens() {
        UserAccount u=player(); u.setActive(false); u.setDeactivatedAt(Instant.now()); users.saveAndFlush(u);
        assertTrue(resets.issue(u.getEmail()).isEmpty());
        u=users.findById(u.getId()).orElseThrow(); u.setActive(true); u.setDeactivatedAt(null); u.setStaffSetupRequired(true); users.saveAndFlush(u);
        assertTrue(resets.issue(u.getEmail()).isEmpty());
        assertTrue(resets.issue("unknown@example.org").isEmpty());
    }
    @Test void emailChangeAndAccountDeactivationRevokeTokens() {
        UserAccount u=player(); String token=resets.issue(u.getEmail()).orElseThrow().token();
        u=users.findById(u.getId()).orElseThrow(); u.setEmail("changed-"+UUID.randomUUID()+"@example.org"); users.saveAndFlush(u); assertInvalid(token);
        String second=resets.issue(u.getEmail()).orElseThrow().token();
        u=users.findById(u.getId()).orElseThrow(); u.setActive(false); u.setDeactivatedAt(Instant.now()); users.saveAndFlush(u);
        assertInvalid(second);
    }
    @Test void concurrentResetCanConsumeTokenOnlyOnce() throws Exception {
        UserAccount u=player(); String token=resets.issue(u.getEmail()).orElseThrow().token();
        CountDownLatch start=new CountDownLatch(1);
        try (var pool=Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Boolean> attempt=()->{start.await();try {resets.reset(token,"AfterReset123!");return true;}catch(ResponseStatusException ex){assertEquals(HttpStatus.BAD_REQUEST,ex.getStatusCode());return false;}};
            var a=pool.submit(attempt); var b=pool.submit(attempt); start.countDown();
            assertNotEquals(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
        }
        assertInvalid(token);
    }
    @Test void invalidPasswordDoesNotConsumeToken() {
        UserAccount u=player(); String token=resets.issue(u.getEmail()).orElseThrow().token();
        assertThrows(ResponseStatusException.class,()->resets.reset(token,"short"));
        assertThrows(ResponseStatusException.class,()->resets.reset(token,"é".repeat(40)));
        resets.reset(token,"AfterReset123!");
    }
}
