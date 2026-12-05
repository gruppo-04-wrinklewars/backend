package com.wrinklewars;

import com.wrinklewars.dto.DeckRequest;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import java.util.*;
import java.time.ZonedDateTime;
import java.time.Instant;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises registration, deck ownership, pack opening, purchases, rewards and social flows on isolated PostgreSQL, including concurrent requests. */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST", matches="true")
class Be16To32PostgresTest {
    @Autowired AuthService auth;
    @Autowired GameService game;
    @Autowired SocialService social;
    @Autowired MatchmakingService matchmaking;
    @Autowired com.wrinklewars.security.SessionIdentityService identity;
    @Autowired ChallengeRepository challenges;
    @Autowired ShopService shop;
    @Autowired UserAccountRepository users;
    @Autowired CardInstanceRepository instances;
    @Autowired CreditTransactionRepository ledger;
    @Autowired CardTransferRepository transfers;
    @Autowired RoleRepository roles;
    @Autowired CardCatalogRepository catalog;

    private UserAccount register() {
        String key = "review_" + UUID.randomUUID().toString().replace("-", "");
        return auth.register(key+"@example.org",key,"Test","Player","LocalTest123!",true,true,AuthService.PRIVACY_POLICY_VERSION);
    }
    private void status(HttpStatus expected, org.junit.jupiter.api.function.Executable action) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, action).getStatusCode());
    }
    @Test void seedAndRegistration() {
        assertEquals(80, catalog.count());
        for (String role : List.of("OWNER", "ADMIN", "DEVELOPER")) {
            int roleId = roles.findByNameIgnoreCase(role).orElseThrow().getId();
            assertTrue(users.findAll().stream().anyMatch(u -> u.getRoleId().equals(roleId) && u.isGameInitialized()));
        }
        UserAccount u = register();
        assertEquals(15, instances.findByUserId(u.getId()).size());
        assertEquals(3, shop.inventory(u.getId()).size());
        assertEquals(1, game.list(u.getId()).size());
        assertEquals(u.getId(), auth.authenticate(u.getEmail(), "LocalTest123!").getId());
        status(HttpStatus.UNAUTHORIZED, () -> auth.authenticate(u.getEmail(), "wrong-password"));
        status(HttpStatus.CONFLICT, () -> auth.register(u.getEmail(),u.getUsername(),"Test","Player","LocalTest123!",true,true,AuthService.PRIVACY_POLICY_VERSION));
    }
    @Test void deckRulesAndOwnership() {
        int a = register().getId(), b = register().getId();
        var starter = game.list(a).getFirst();
        var ids = starter.cardIds();
        assertEquals(Boolean.TRUE, game.validate(a, ids).get("valid"), "starter deck must respect rules");
        assertEquals(Boolean.FALSE, game.validate(a, ids.subList(0, 14)).get("valid"));
        assertEquals(Boolean.FALSE, game.validate(a, Collections.nCopies(15, ids.getFirst())).get("valid"));
        var unknown = new ArrayList<>(ids); unknown.set(0, (long) Integer.MAX_VALUE);
        assertEquals(Boolean.FALSE, game.validate(a, unknown).get("valid"));
        var created = game.save(a, null, new DeckRequest("Review deck", ids));
        long id = ((Number) created.id()).longValue();
        assertEquals("Review deck", game.detail(a,id).name());
        status(HttpStatus.NOT_FOUND, () -> game.detail(b,id));
        status(HttpStatus.NOT_FOUND, () -> game.rename(b,id,"Forbidden"));
        status(HttpStatus.NOT_FOUND, () -> game.delete(b,id));
        assertEquals("Renamed", game.rename(a,id,"Renamed").name());
        game.delete(a,id);
        status(HttpStatus.NOT_FOUND, () -> game.detail(a,id));
    }
    @Test void packOwnershipAndSingleOpening() {
        int a = register().getId(), b = register().getId();
        long pack = shop.inventory(a).getFirst().id();
        status(HttpStatus.NOT_FOUND, () -> shop.open(b,pack));
        int before = instances.findByUserId(a).size();
        assertEquals(5, shop.open(a,pack).size());
        assertEquals(before+5, instances.findByUserId(a).size());
        status(HttpStatus.CONFLICT, () -> shop.open(a,pack));
        assertEquals(before+5, instances.findByUserId(a).size());
        assertEquals(2, shop.inventory(a).size());
    }
    @Test void purchaseAndDailyReward() {
        UserAccount u = register(); int id = u.getId();
        status(HttpStatus.CONFLICT, () -> shop.purchase(id,"MEMORIES"));
        u = users.findById(id).orElseThrow();
        u.setCreditBalance(100); users.saveAndFlush(u);
        var purchase = shop.purchase(id,"MEMORIES");
        assertEquals(0, purchase.credits());
        assertEquals(1, ledger.findByUserIdOrderByCreatedAtDesc(id).stream().filter(t -> t.getAmount()==-100).count());
        u = users.findById(id).orElseThrow();
        u.setLastLoginAt(ZonedDateTime.now(EconomyService.ROMA).minusDays(1).toInstant()); users.saveAndFlush(u);
        String email = u.getEmail();
        auth.authenticate(email,"LocalTest123!"); auth.authenticate(email,"LocalTest123!");
        assertEquals(3, users.findById(id).orElseThrow().getCreditBalance());
        assertEquals(1, ledger.findByUserIdOrderByCreatedAtDesc(id).stream().filter(t -> t.getAmount()==3).count());
    }
    @Test void tradeTransfersOnlyAfterFinalApproval() {
        int a = register().getId(), b = register().getId(), outsider = register().getId();
        int modelA = instances.findByUserId(a).getFirst().getCardId();
        int modelB = instances.findByUserId(b).stream().map(CardInstance::getCardId).filter(x -> x != modelA).findFirst().orElseThrow();
        long offered = instances.saveAndFlush(new CardInstance(a,modelA)).getId();
        long returned = instances.saveAndFlush(new CardInstance(b,modelB)).getId();
        var request = social.sendTrade(a,b,offered);
        assertEquals("PENDING",request.status());
        assertEquals(a, instances.findById(offered).orElseThrow().getUserId());
        assertEquals("LOCKED_TRADE", instances.findById(offered).orElseThrow().getStatus());
        status(HttpStatus.FORBIDDEN, () -> social.counterTrade(outsider,request.id(),returned));
        assertEquals("COUNTER_OFFERED", social.counterTrade(b,request.id(),returned).status());
        assertEquals(b, instances.findById(returned).orElseThrow().getUserId());
        status(HttpStatus.FORBIDDEN, () -> social.acceptTrade(b,request.id()));
        assertEquals("ACCEPTED", social.acceptTrade(a,request.id()).status());
        assertEquals(b, instances.findById(offered).orElseThrow().getUserId());
        assertEquals(a, instances.findById(returned).orElseThrow().getUserId());
        assertEquals("AVAILABLE", instances.findById(offered).orElseThrow().getStatus());
        assertEquals("AVAILABLE", instances.findById(returned).orElseThrow().getStatus());
        assertEquals(2, transfers.findAll().stream().filter(t -> request.id().equals(t.getTradeId())).count());
        status(HttpStatus.CONFLICT, () -> social.acceptTrade(a,request.id()));
    }
    @Test void automaticChallengeRemainsPendingUntilRecipientAccepts() {
        UserAccount sender=register(), recipient=register();
        var request=new org.springframework.mock.web.MockHttpServletRequest();
        request.setSession(new org.springframework.mock.web.MockHttpSession());
        com.wrinklewars.security.SessionIdentityService.bind(request,recipient);
        identity.recordPresence(request,recipient);
        try {
            long deckId=((Number)game.list(sender.getId()).getFirst().id()).longValue();
            var invitation=matchmaking.send(sender.getId(),deckId);
            assertEquals(recipient.getId(),invitation.challengedId());
            assertEquals("PENDING",invitation.status());
            assertEquals("PENDING",challenges.findById(invitation.id()).orElseThrow().getStatus());
            assertFalse(game.isRunning(invitation.id()));
            status(HttpStatus.CONFLICT,()->matchmaking.send(sender.getId(),deckId));
            assertEquals("DECLINED",social.rejectChallenge(recipient.getId(),invitation.id(),false).status());
        } finally { request.getSession(false).invalidate(); }
    }

    @Test void secondLoginSameDayUpdatesTimestampWithoutDuplicateReward() {
        UserAccount user=register();
        Instant before=java.time.LocalDate.now(EconomyService.ROMA).atStartOfDay(EconomyService.ROMA).toInstant();
        user.setLastLoginAt(before); users.saveAndFlush(user);
        int balance=user.getCreditBalance(), streak=user.getDailyStreak();
        var logged=auth.authenticate(user.getEmail(),"LocalTest123!");
        assertTrue(logged.getLastLoginAt().isAfter(before));
        assertEquals(balance,logged.getCreditBalance());
        assertEquals(streak,logged.getDailyStreak());
    }

    private List<Boolean> race(Callable<Boolean> operation) throws Exception {
        CountDownLatch ready = new CountDownLatch(2), go = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> work = () -> { ready.countDown(); if (!go.await(10,TimeUnit.SECONDS)) throw new TimeoutException(); return operation.call(); };
            var first = executor.submit(work); var second = executor.submit(work);
            try { assertTrue(ready.await(10,TimeUnit.SECONDS)); go.countDown(); return List.of(first.get(30,TimeUnit.SECONDS),second.get(30,TimeUnit.SECONDS)); }
            finally { go.countDown(); first.cancel(true); second.cancel(true); executor.shutdownNow(); }
        }
    }
    private boolean conflictOrSuccess(Runnable operation) {
        try { operation.run(); return true; }
        catch (ResponseStatusException e) { assertEquals(HttpStatus.CONFLICT,e.getStatusCode()); return false; }
    }
    @Test void concurrentPurchaseAndOpening() throws Exception {
        UserAccount u = register(); int id = u.getId();
        u = users.findById(id).orElseThrow(); u.setCreditBalance(100); users.saveAndFlush(u);
        assertEquals(1, race(() -> conflictOrSuccess(() -> shop.purchase(id,"MEMORIES"))).stream().filter(Boolean::booleanValue).count());
        assertEquals(0, users.findById(id).orElseThrow().getCreditBalance());
        long pack = shop.inventory(id).getFirst().id(); int before = instances.findByUserId(id).size();
        assertEquals(1, race(() -> conflictOrSuccess(() -> assertEquals(5,shop.open(id,pack).size()))).stream().filter(Boolean::booleanValue).count());
        assertEquals(before+5, instances.findByUserId(id).size());
    }
}
