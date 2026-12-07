package com.wrinklewars;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises real concurrent purchases, pack opening, daily logins and staff benefits using independent PostgreSQL transactions. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named="WW_ERASURE_DB_TEST",matches="true")
class ShopConcurrencyPostgresTest {
    @Autowired AuthService auth;
    @Autowired AccountService accounts;
    @Autowired ShopService shop;
    @Autowired UserAccountRepository users;
    @Autowired PackPurchaseRepository purchases;
    @Autowired CardInstanceRepository instances;
    @Autowired PurchasedCardRepository purchasedCards;
    @Autowired CreditTransactionRepository ledger;
    @Autowired BackofficeManagementService management;
    @Autowired RoleRepository roles;
    @Autowired CardPackRepository packCatalog;
    private UserAccount register() {
        String key="race_"+UUID.randomUUID().toString().replace("-","");
        return auth.register(key+"@example.org",key,"Test","Player","TestPassword123!");
    }
    private List<Boolean> race(Callable<Boolean> operation) throws Exception {
        CountDownLatch ready=new CountDownLatch(2),start=new CountDownLatch(1);
        try(var executor=Executors.newFixedThreadPool(2)) {
            Callable<Boolean> task=()->{ready.countDown();if(!start.await(10,TimeUnit.SECONDS))throw new TimeoutException();return operation.call();};
            Future<Boolean> first=executor.submit(task),second=executor.submit(task);
            try {assertTrue(ready.await(10,TimeUnit.SECONDS));start.countDown();return List.of(first.get(30,TimeUnit.SECONDS),second.get(30,TimeUnit.SECONDS));}
            finally {start.countDown();first.cancel(true);second.cancel(true);executor.shutdownNow();}
        }
    }
    private boolean conflictOrSuccess(Runnable operation) {
        try {operation.run();return true;}
        catch(ResponseStatusException ex){assertEquals(HttpStatus.CONFLICT,ex.getStatusCode());return false;}
    }
    @Test void onlyOnePurchaseWithExactlyEnoughCredits() throws Exception {
        UserAccount user=register();int id=user.getId();
        try {
            user=users.findById(id).orElseThrow();user.setCreditBalance(100);users.saveAndFlush(user);
            int before=purchases.findByUserIdOrderByPurchasedAtDesc(id).size();
            var results=race(()->conflictOrSuccess(()->shop.purchase(id,"MEMORIES")));
            assertEquals(1,results.stream().filter(Boolean::booleanValue).count());
            assertEquals(0,users.findById(id).orElseThrow().getCreditBalance());
            assertEquals(before+1,purchases.findByUserIdOrderByPurchasedAtDesc(id).size());
            assertEquals(1,ledger.findByUserIdOrderByCreatedAtDesc(id).stream().filter(t->t.getAmount()==-100&&t.getPurchaseId()!=null).count());
        } finally {accounts.delete(users.findById(id).orElseThrow());}
    }
    @Test void openingSamePackConcurrentlyCreatesOnlyFiveUniqueInstances() throws Exception {
        int id=register().getId();
        try {
            Long pack=purchases.findByUserIdOrderByPurchasedAtDesc(id).getFirst().getId();
            int before=instances.findByUserId(id).size();
            var results=race(()->conflictOrSuccess(()->assertEquals(5,shop.open(id,pack).size())));
            assertEquals(1,results.stream().filter(Boolean::booleanValue).count());
            assertEquals(before+5,instances.findByUserId(id).size());
            assertEquals("OPENED",purchases.findById(pack).orElseThrow().getStatus());
            var rows=purchasedCards.findByPurchaseId(pack);assertEquals(5,rows.size());
            assertEquals(5,rows.stream().map(PurchasedCard::getCardInstanceId).distinct().count());
            assertEquals(5,rows.stream().map(r->instances.findById(r.getCardInstanceId()).orElseThrow().getCardId()).distinct().count());
        } finally {accounts.delete(users.findById(id).orElseThrow());}
    }
    @Test void simultaneousDailyLoginsCreditOnlyOnce() throws Exception {
        UserAccount user=register();int id=user.getId();String email=user.getEmail();
        try {
            user=users.findById(id).orElseThrow();user.setLastLoginAt(java.time.ZonedDateTime.now(EconomyService.ROMA).minusDays(1).toInstant());users.saveAndFlush(user);
            var results=race(()->{auth.authenticate(email,"TestPassword123!");return true;});
            assertEquals(List.of(true,true),results);
            assertEquals(3,users.findById(id).orElseThrow().getCreditBalance());
            assertEquals(2,users.findById(id).orElseThrow().getDailyStreak());
            assertEquals(2,users.findById(id).orElseThrow().getBestStreak());
            assertEquals(1,ledger.findByUserIdOrderByCreatedAtDesc(id).stream().filter(t->t.getAmount()==3).count());
        } finally {accounts.delete(users.findById(id).orElseThrow());}
    }
    @Test void concurrentStaffSelfCreditsNeverLoseSuccessfulAdjustments() throws Exception {
        UserAccount staff=register();int id=staff.getId();
        try {
            staff.setRoleId(roles.findByNameIgnoreCase("DEVELOPER").orElseThrow().getId());users.saveAndFlush(staff);
            int before=users.findById(id).orElseThrow().getCreditBalance();
            // Both valid requests must commit; a lock exception or a lost adjustment fails this test.
            assertEquals(List.of(true,true),race(()->{management.credits(id,id,Map.of("amount",10,"reason","Concurrent test"));return true;}));
            assertEquals(before+20,users.findById(id).orElseThrow().getCreditBalance().intValue());
            assertEquals(2,ledger.findByUserIdOrderByCreatedAtDesc(id).stream().filter(t->t.getAmount()==10).count());
        } finally {accounts.delete(users.findById(id).orElseThrow());}
    }
    @Test void concurrentStaffGiftsCreateDistinctFreePacks() throws Exception {
        UserAccount staff=register();int id=staff.getId();
        try {
            staff.setRoleId(roles.findByNameIgnoreCase("DEVELOPER").orElseThrow().getId());users.saveAndFlush(staff);
            int packId=packCatalog.findByName("MEMORIES").orElseThrow().getId();
            var before=purchases.findByUserIdOrderByPurchasedAtDesc(id).stream().map(PackPurchase::getId).toList();
            int balance=users.findById(id).orElseThrow().getCreditBalance();
            assertEquals(List.of(true,true),race(()->{management.gift(id,id,Map.of("packId",packId,"reason","Concurrent test"));return true;}));
            var added=purchases.findByUserIdOrderByPurchasedAtDesc(id).stream().filter(p->!before.contains(p.getId())).toList();
            assertEquals(2,added.size());assertEquals(2,added.stream().map(PackPurchase::getId).distinct().count());assertTrue(added.stream().allMatch(p->p.getCreditsSpent()==0));assertEquals(balance,users.findById(id).orElseThrow().getCreditBalance());
        } finally {accounts.delete(users.findById(id).orElseThrow());}
    }
}
