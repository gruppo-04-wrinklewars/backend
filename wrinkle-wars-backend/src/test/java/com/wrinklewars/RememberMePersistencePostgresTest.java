package com.wrinklewars;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import com.wrinklewars.security.SessionIdentityService;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

/** Real committed PostgreSQL transactions exercise durable device secrets and account revocation. */
@SpringBootTest @ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class RememberMePersistencePostgresTest {
    @Autowired AuthService auth;
    @Autowired RememberMeService remember;
    @Autowired UserAccountRepository users;
    @Autowired RememberMeTokenRepository tokens;
    @Autowired RoleRepository roles;
    @Autowired AccountService accounts;
    @Autowired PasswordResetService resets;
    @Autowired BackofficeManagementService management;
    @Autowired CreditTransactionRepository ledger;
    @Autowired BackofficeArchiveService archive;
    @Autowired JdbcTemplate db;
    private final List<Integer> created=new ArrayList<>();
    private static final String PASSWORD="LocalTest123!";
    private UserAccount player(){
        String k="be87_"+UUID.randomUUID().toString().replace("-","");
        var u=auth.register(k+"@example.org",k,"Test","Player",PASSWORD);created.add(u.getId());return u;
    }
    private UserAccount fresh(Integer id){return users.findById(id).orElseThrow();}
    private int role(String name){return roles.findByNameIgnoreCase(name).orElseThrow().getId();}
    private UserAccount admin(){var u=player();u.setRoleId(role("ADMIN"));return users.saveAndFlush(u);}
    private RememberMeService.Issued issue(UserAccount u){return remember.issue(u).orElseThrow();}
    @AfterEach void cleanup(){for(int id:created)users.findById(id).ifPresent(accounts::delete);}
    @Test void issuanceStoresHashOnlyAndAbsoluteExpiry(){
        var u=player();var i=issue(u);
        var r=db.queryForMap("select token_hash, previous_hash, created_at, expires_at, last_used_at from remember_me_tokens where id=?",i.deviceId());
        String hash=(String)r.get("token_hash");assertTrue(hash.matches("[0-9a-f]{64}"));assertFalse(hash.equals(i.token()));
        assertNull(r.get("previous_hash"));assertNull(r.get("last_used_at"));
        assertEquals(1L,tokens.countByUserId(u.getId()));assertTrue(remember.deviceActive(u,i.deviceId()));
        assertTrue(Math.abs(Duration.between(Instant.now(),i.expiresAt()).minus(Duration.ofDays(30)).toMillis())<5000);
        assertFalse(i.toString().contains(i.token()));
    }
    @Test void oneSuccessorAndGraceReplayNeverIssuesCookie(){
        var u=player();var i=issue(u);var first=remember.restore(i.token()).orElseThrow();
        assertNotNull(first.replacement());assertFalse(first.replacement().equals(i.token()));assertEquals(i.deviceId(),first.deviceId());
        assertTrue(Math.abs(Duration.between(i.expiresAt(),first.expiresAt()).toNanos())<=1000);
        var replay=remember.restore(i.token()).orElseThrow();assertNull(replay.replacement());
        assertNull(remember.restore(first.replacement()).orElseThrow().replacement());
        assertFalse(first.toString().contains(first.replacement()));
    }
    @Test void expiredGraceRejectsPredecessorButCurrentRotates(){
        var i=issue(player());var first=remember.restore(i.token()).orElseThrow();
        db.update("update remember_me_tokens set previous_valid_until=? where id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(1)),i.deviceId());
        assertTrue(remember.restore(i.token()).isEmpty());
        var next=remember.restore(first.replacement()).orElseThrow();assertNotNull(next.replacement());assertFalse(next.replacement().equals(first.replacement()));
    }
    @Test void malformedAndWrongSecretCannotRestoreOrRevoke(){
        var u=player();var i=issue(u);String wrong=i.deviceId()+"."+"A".repeat(43);
        assertTrue(remember.restore("malformed").isEmpty());assertTrue(remember.restore(wrong).isEmpty());remember.revokeCookie(wrong);
        assertTrue(remember.deviceActive(u,i.deviceId()));
    }
    @Test void expiryAndCleanupCannotExtendLifetime(){
        var u=player();var i=issue(u);
        db.update("update remember_me_tokens set expires_at=? where id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(1)),i.deviceId());
        assertTrue(remember.restore(i.token()).isEmpty());assertFalse(remember.deviceActive(u,i.deviceId()));
        assertTrue(remember.purgeExpired()>=1);assertEquals(0L,tokens.countByUserId(u.getId()));
    }
    @Test void revocationIsDeviceScopedAndVerified(){
        var u=player();var other=player();var a=issue(u);var b=issue(u);
        remember.revokeDevice(other.getId(),a.deviceId());assertTrue(remember.deviceActive(u,a.deviceId()));
        remember.revokeCookie(a.token());assertTrue(remember.restore(a.token()).isEmpty());assertTrue(remember.deviceActive(u,b.deviceId()));
        remember.revokeDevice(u.getId(),b.deviceId());assertTrue(remember.restore(b.token()).isEmpty());
    }
    @Test void staffAndUnavailablePlayersCannotReceiveTokens(){
        var u=player();var staff=admin();assertTrue(remember.issue(staff).isEmpty());
        u.setActive(false);u.setDeactivatedAt(Instant.now());u=users.saveAndFlush(u);assertTrue(remember.issue(u).isEmpty());
        assertEquals(0L,tokens.countByUserId(staff.getId()));
    }
    @Test void passwordChangeAndResetRevokeEveryDevice(){
        var u=player();var a=issue(u);var b=issue(u);String oldStamp=SessionIdentityService.stamp(u);
        u=auth.changePassword(u,PASSWORD,"NewLocalPassword456!");assertNotEquals(oldStamp,SessionIdentityService.stamp(u));
        assertEquals(0L,tokens.countByUserId(u.getId()));assertTrue(remember.restore(a.token()).isEmpty());assertTrue(remember.restore(b.token()).isEmpty());
        var c=issue(u);var delivery=resets.issue(u.getEmail()).orElseThrow();resets.reset(delivery.token(),"ResetLocalPassword789!");
        assertEquals(0L,tokens.countByUserId(u.getId()));assertTrue(remember.restore(c.token()).isEmpty());
    }
    @Test void roleRoundTripAndReactivationNeverResurrectOldDevices(){
        var admin=admin();var u=player();var old=issue(u);String stamp=SessionIdentityService.stamp(u);
        management.role(admin.getId(),u.getId(),Map.of("roleId",role("DEVELOPER")));
        management.role(admin.getId(),u.getId(),Map.of("roleId",role("USER")));
        assertEquals(0L,tokens.countByUserId(u.getId()));assertTrue(remember.restore(old.token()).isEmpty());
        u=fresh(u.getId());assertNotEquals(stamp,SessionIdentityService.stamp(u));var second=issue(u);
        management.accountState(admin.getId(),u.getId(),Map.of("active",false));
        management.accountState(admin.getId(),u.getId(),Map.of("active",true));
        assertEquals(0L,tokens.countByUserId(u.getId()));assertTrue(remember.restore(second.token()).isEmpty());
    }
    @Test void evenDirectRoleRoundTripInvalidatesCredentialStamp(){
        var u=player();var i=issue(u);u.setRoleId(role("DEVELOPER"));users.saveAndFlush(u);
        u=fresh(u.getId());u.setRoleId(role("USER"));u=users.saveAndFlush(u);
        assertFalse(remember.deviceActive(u,i.deviceId()));assertTrue(remember.restore(i.token()).isEmpty());
    }
    @Test void erasureCascadesAndArchiveCannotExposeCredentialRows(){
        var u=player();var i=issue(u);assertFalse(archive.row(u).containsKey("authEpoch"));
        assertFalse(archive.tables().stream().anyMatch(t->t.containsValue("remember_me_tokens")));
        accounts.delete(u);assertFalse(users.existsById(u.getId()));assertFalse(tokens.existsById(i.deviceId()));
        assertTrue(remember.restore(i.token()).isEmpty());
    }
    @Test void concurrentRestoresProduceOneSuccessorAndOneDailyReward() throws Exception {
        var u=player();u.setLastLoginAt(ZonedDateTime.now(EconomyService.ROMA).minusDays(1).toInstant());u=users.saveAndFlush(u);
        int id=u.getId();var i=issue(u);CountDownLatch ready=new CountDownLatch(2),start=new CountDownLatch(1);
        try(var executor=Executors.newFixedThreadPool(2)){
            Callable<Optional<RememberMeService.Restored>> task=()->{ready.countDown();if(!start.await(10,TimeUnit.SECONDS))throw new TimeoutException();return remember.restore(i.token());};
            var a=executor.submit(task);var b=executor.submit(task);
            try{assertTrue(ready.await(10,TimeUnit.SECONDS));start.countDown();
                var results=List.of(a.get(30,TimeUnit.SECONDS).orElseThrow(),b.get(30,TimeUnit.SECONDS).orElseThrow());
                assertEquals(1,results.stream().filter(x->x.replacement()!=null).count());
            }finally{start.countDown();a.cancel(true);b.cancel(true);executor.shutdownNow();}
        }
        u=fresh(id);assertEquals(3,u.getCreditBalance());assertEquals(2,u.getDailyStreak());assertEquals(2,u.getBestStreak());
        assertEquals(1,ledger.findByUserIdOrderByCreatedAtDesc(id).stream().filter(t->t.getAmount()==3).count());
    }
}
