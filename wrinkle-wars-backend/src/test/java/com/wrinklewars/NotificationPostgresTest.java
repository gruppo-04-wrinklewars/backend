package com.wrinklewars;

import com.wrinklewars.dto.NotificationResponse;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.*;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises persistent inbox authorization, read state, event delivery, deduplication, account erasure and rollback on isolated PostgreSQL. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class NotificationPostgresTest {
    @Autowired NotificationService notifications;
    @Autowired NotificationScheduler scheduler;
    @Autowired SocialService social;
    @Autowired GameService game;
    @Autowired AuthService auth;
    @Autowired AccountService accounts;
    @Autowired MaintenanceService maintenance;
    @Autowired BackofficeManagementService management;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired DeckRepository decks;
    @Autowired CardInstanceRepository cards;
    @Autowired ChallengeRepository challenges;
    @Autowired TradeRepository trades;
    @Autowired ActiveBattleRepository battles;
    @Autowired StaticPageRepository publications;
    @Autowired EntityManager em;
    @Autowired WebApplicationContext context;
    @Autowired PlatformTransactionManager transactions;
    MockMvc mvc;
    @BeforeEach void setup() { mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build(); }
    UserAccount player() {
        String key="notice_"+UUID.randomUUID().toString().replace("-", "");
        return auth.register(key+"@example.org",key,"Test","Player","LocalTest123!");
    }
    MockHttpSession session(UserAccount u) {
        var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;
    }
    Deck deck(UserAccount u) {return decks.findByUserIdOrderByUpdatedAtDesc(u.getId()).getFirst();}
    Long spare(UserAccount u) {
        int model=cards.findByUserId(u.getId()).getFirst().getCardId();
        return cards.saveAndFlush(new CardInstance(u.getId(),model)).getId();
    }
    Challenge pending(UserAccount a,UserAccount b) {
        Deck d=deck(a);return challenges.saveAndFlush(new Challenge(a.getId(),b.getId(),d.getId(),d.getGameModeId(),Instant.now().plusSeconds(3600)));
    }
    NotificationResponse one(int uid,NotificationType type,Long challengeId,Long tradeId) {
        return notifications.list(uid,0,100,false).items().stream().filter(n->n.type()==type && Objects.equals(n.challengeId(),challengeId) && Objects.equals(n.tradeId(),tradeId)).findFirst().orElseThrow();
    }
    long count(int uid,NotificationType type,Long challengeId,Long tradeId) {
        return notifications.list(uid,0,100,false).items().stream().filter(n->n.type()==type && Objects.equals(n.challengeId(),challengeId) && Objects.equals(n.tradeId(),tradeId)).count();
    }
    @Test void authenticationCsrfAndPaginationAreEnforced() throws Exception {
        var a=player();var s=session(a);
        mvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/notifications/unread-count")).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/notifications/read-all").session(s)).andExpect(status().isForbidden());
        mvc.perform(get("/api/notifications").session(s).param("size","101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/notifications").session(s).param("page","-1")).andExpect(status().isBadRequest());
    }
    @Test void readUnreadArePersistentIdempotentAndOwnerScoped() throws Exception {
        var a=player();var b=player();long challenge=pending(a,b).getId();
        notifications.challenge(NotificationType.CHALLENGE_RECEIVED,b.getId(),a.getId(),challenge);
        var n=one(b.getId(),NotificationType.CHALLENGE_RECEIVED,challenge,null);
        assertFalse(n.isRead());assertNull(n.readAt());assertEquals(a.getUsername(),n.actorName());
        var other=session(a);var owner=session(b);
        mvc.perform(patch("/api/notifications/"+n.id()+"/read").session(other).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(patch("/api/notifications/"+n.id()+"/read").session(owner).with(csrf())).andExpect(status().isNoContent());
        Instant readAt=one(b.getId(),n.type(),challenge,null).readAt();assertNotNull(readAt);
        mvc.perform(patch("/api/notifications/"+n.id()+"/read").session(owner).with(csrf())).andExpect(status().isNoContent());
        assertEquals(readAt,one(b.getId(),n.type(),challenge,null).readAt());
        mvc.perform(get("/api/notifications").session(session(b))).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].isRead").value(true)).andExpect(jsonPath("$.items[0].eventKey").doesNotExist());
        mvc.perform(get("/api/notifications/unread-count").session(owner)).andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
        mvc.perform(patch("/api/notifications/"+n.id()+"/unread").session(owner).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/notifications").session(owner).param("unreadOnly","true")).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].isRead").value(false)).andExpect(jsonPath("$.items[0].readAt").value(nullValue()));
    }
    @Test void noPlayerDeletionAndDeactivationRetainTheInbox() throws Exception {
        var a=player();var b=player();int uid=b.getId();long challenge=pending(a,b).getId();
        notifications.challenge(NotificationType.CHALLENGE_RECEIVED,uid,a.getId(),challenge);
        var n=one(uid,NotificationType.CHALLENGE_RECEIVED,challenge,null);
        mvc.perform(delete("/api/notifications/"+n.id()).session(session(b)).with(csrf())).andExpect(status().is4xxClientError());
        assertEquals(1,notifications.list(uid,0,10,false).total());
        notifications.setRead(uid,n.id(),true);
        accounts.deactivate(users.findById(uid).orElseThrow());
        assertEquals(1,notifications.list(uid,0,10,false).total());
        var restored=users.findById(uid).orElseThrow();restored.setActive(true);restored.setDeactivatedAt(null);users.saveAndFlush(restored);
        mvc.perform(get("/api/notifications").session(session(restored))).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].isRead").value(true));
    }
    @Test void readAllAndPaginationDoNotAffectOtherAccounts() throws Exception {
        var a=player();var b=player();
        for(int i=0;i<3;i++){long id=pending(a,b).getId();notifications.challenge(NotificationType.CHALLENGE_RECEIVED,b.getId(),a.getId(),id);}
        long id=pending(b,a).getId();notifications.challenge(NotificationType.CHALLENGE_RECEIVED,a.getId(),b.getId(),id);
        var p0=notifications.list(b.getId(),0,2,false);var p1=notifications.list(b.getId(),1,2,false);
        assertEquals(3,p0.total());assertEquals(2,p0.totalPages());assertEquals(1,p1.items().size());
        assertFalse(p0.items().stream().anyMatch(x->x.id().equals(p1.items().getFirst().id())));
        mvc.perform(patch("/api/notifications/read-all").session(session(b)).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.updated").value(3));
        assertEquals(0,notifications.unreadCount(b.getId()).count());assertEquals(1,notifications.unreadCount(a.getId()).count());
        assertEquals(3,notifications.list(b.getId(),0,10,false).total());
        assertEquals(0,notifications.readAll(b.getId()).updated());
    }
    @Test void challengeReceiptRejectionCancellationAndExpiryAreDeliveredOnce() {
        var a=player();var b=player();long id=social.sendChallenge(a.getId(),b.getId(),deck(a).getId()).id();
        one(b.getId(),NotificationType.CHALLENGE_RECEIVED,id,null);
        social.rejectChallenge(b.getId(),id,false);social.rejectChallenge(b.getId(),id,false);
        assertEquals(1,count(a.getId(),NotificationType.CHALLENGE_DECLINED,id,null));
        long cancelled=social.sendChallenge(a.getId(),b.getId(),deck(a).getId()).id();
        social.rejectChallenge(a.getId(),cancelled,true);one(b.getId(),NotificationType.CHALLENGE_CANCELLED,cancelled,null);
        var expired=pending(a,b);expired.setCreatedAt(Instant.now().minusSeconds(120));expired.setExpiresAt(Instant.now().minusSeconds(60));challenges.saveAndFlush(expired);
        scheduler.expire();scheduler.expire();
        assertEquals(1,count(a.getId(),NotificationType.CHALLENGE_EXPIRED,expired.getId(),null));
        assertEquals(1,count(b.getId(),NotificationType.CHALLENGE_EXPIRED,expired.getId(),null));
    }
    @Test void challengeAcceptanceAndBattleSettlementNotifyParticipants() {
        var a=player();var b=player();long id=social.sendChallenge(a.getId(),b.getId(),deck(a).getId()).id();
        var started=social.acceptChallenge(b.getId(),id,deck(b).getId());assertEquals("IN_PROGRESS",started.status());
        one(a.getId(),NotificationType.CHALLENGE_ACCEPTED,id,null);
        // Force a separate valid battle to be due without sleeping or modifying the engine rules.
        var x=player();var y=player();var c=pending(x,y);Instant start=Instant.now().minusSeconds(10);c.setCreatedAt(start.minusSeconds(1));c.setAcceptedAt(start);challenges.saveAndFlush(c);
        battles.saveAndFlush(new ActiveBattle(c.getId(),start,1,42L,0,20,"HOUSE_POINTS_ZERO",y.getId(),"{\"seed\":42,\"turns\":[]}"));
        game.completeDueBattles();game.completeDueBattles();
        assertEquals(1,count(x.getId(),NotificationType.BATTLE_COMPLETED,c.getId(),null));
        assertEquals(1,count(y.getId(),NotificationType.BATTLE_COMPLETED,c.getId(),null));
    }
    @Test void tradeReceiptAndRecipientAcceptanceKeepOneForOneRules() {
        var a=player();var b=player();long first=spare(a),second=spare(b);
        int model=cards.findById(second).orElseThrow().getCardId();
        long id=social.sendTrade(a.getId(),b.getId(),first,model).id();one(b.getId(),NotificationType.TRADE_RECEIVED,null,id);
        assertEquals("AVAILABLE",cards.findById(second).orElseThrow().getStatus());
        social.acceptTrade(b.getId(),id);
        assertEquals(0,count(a.getId(),NotificationType.TRADE_COUNTER_OFFERED,null,id));
        one(a.getId(),NotificationType.TRADE_ACCEPTED,null,id);one(b.getId(),NotificationType.TRADE_ACCEPTED,null,id);
        assertEquals(b.getId(),cards.findById(first).orElseThrow().getUserId());assertEquals(a.getId(),cards.findById(second).orElseThrow().getUserId());
    }
    @Test void tradeRejectionCancellationAndExpiryNotifyWithoutDuplicates() {
        var a=player();var b=player();long spare=spare(a);int model=cards.findById(spare(b)).orElseThrow().getCardId();
        long declined=social.sendTrade(a.getId(),b.getId(),spare,model).id();social.rejectTrade(b.getId(),declined,false);social.rejectTrade(b.getId(),declined,false);
        assertEquals(1,count(a.getId(),NotificationType.TRADE_DECLINED,null,declined));
        long cancelled=social.sendTrade(a.getId(),b.getId(),spare,model).id();social.rejectTrade(a.getId(),cancelled,true);one(b.getId(),NotificationType.TRADE_CANCELLED,null,cancelled);
        var expired=new Trade(a.getId(),b.getId(),Instant.now().plusSeconds(10));expired.setCreatedAt(Instant.now().minusSeconds(120));expired.setExpiresAt(Instant.now().minusSeconds(60));trades.saveAndFlush(expired);
        social.expire();social.expire();assertEquals(1,count(a.getId(),NotificationType.TRADE_EXPIRED,null,expired.getId()));assertEquals(1,count(b.getId(),NotificationType.TRADE_EXPIRED,null,expired.getId()));
    }
    @Test void announcementsAreDeliveredOnlyWhenPublicAndPersistAfterWithdrawal() {
        var a=player();var staff=player();staff.setRoleId(roles.findByNameIgnoreCase("DEVELOPER").orElseThrow().getId());users.saveAndFlush(staff);
        var page=management.publication(staff.getId(),null,Map.of("kind","annuncio","title","Test announcement","content","Test","publishAt",Instant.now().plusSeconds(600).toString()));
        int id=((Number)page.get("id")).intValue();notifications.publishAnnouncements();
        assertFalse(notifications.list(a.getId(),0,100,false).items().stream().anyMatch(n->Objects.equals(n.publicationId(),id)));
        var p=publications.findById(id).orElseThrow();p.setPublishAt(Instant.now());publications.saveAndFlush(p);
        scheduler.publish();scheduler.publish();
        var notice=notifications.list(a.getId(),0,100,false).items().stream().filter(n->Objects.equals(n.publicationId(),id)).findFirst().orElseThrow();
        assertEquals(NotificationType.ANNOUNCEMENT_PUBLISHED,notice.type());assertEquals(1,notifications.list(a.getId(),0,100,false).items().stream().filter(n->Objects.equals(n.publicationId(),id)).count());
        notifications.setRead(a.getId(),notice.id(),true);notifications.publishAnnouncements();
        management.withdrawPublication(staff.getId(),id);em.clear();
        var retained=notifications.list(a.getId(),0,100,false).items().stream().filter(n->n.id().equals(notice.id())).findFirst().orElseThrow();assertNull(retained.publicationId());assertTrue(retained.isRead());
    }
    @Test void maintenanceSchedulingNotifiesOnlyOnEffectiveChanges() {
        var a=player();var staff=player();Instant start=Instant.now().plusSeconds(600).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        var payload=Map.<String,Object>of("startsAt",start.toString(),"endsAt",start.plusSeconds(600).toString(),"message","Test maintenance");
        maintenance.schedule(staff.getId(),payload);maintenance.schedule(staff.getId(),payload);
        assertEquals(1,count(a.getId(),NotificationType.MAINTENANCE_SCHEDULED,null,null));
        maintenance.cancel(staff.getId());assertEquals(1,count(a.getId(),NotificationType.MAINTENANCE_SCHEDULED,null,null));
    }
    @Test void erasureRemovesPersonalInboxAndAnonymizesSurvivingNotices() {
        var a=player();var b=player();int uid=a.getId(),other=b.getId();long id=pending(a,b).getId();
        notifications.challenge(NotificationType.CHALLENGE_RECEIVED,other,uid,id);
        notifications.challenge(NotificationType.CHALLENGE_ACCEPTED,uid,other,id);
        accounts.delete(a);
        assertEquals(0,notifications.list(uid,0,100,false).total());
        var retained=one(other,NotificationType.CHALLENGE_RECEIVED,id,null);
        assertNull(retained.actorId());assertNull(retained.actorName());assertFalse(retained.message().contains(a.getUsername()));
    }
    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void rollbackDoesNotLeaveNotificationOrAccountRows() {
        var tx=new TransactionTemplate(transactions);Integer[] ids=tx.execute(status->{var a=player();var b=player();long id=pending(a,b).getId();notifications.challenge(NotificationType.CHALLENGE_RECEIVED,b.getId(),a.getId(),id);assertEquals(1,notifications.unreadCount(b.getId()).count());status.setRollbackOnly();return new Integer[]{a.getId(),b.getId()};});
        assertFalse(users.existsById(ids[0]));assertFalse(users.existsById(ids[1]));assertEquals(0,notifications.list(ids[1],0,10,false).total());
    }
    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void concurrentDuplicateDeliveryIsIdempotentAcrossTransactions() throws Exception {
        var tx=new TransactionTemplate(transactions);
        long[] ids=tx.execute(status->{var a=player();var b=player();return new long[]{a.getId(),b.getId(),pending(a,b).getId()};});
        int sender=(int)ids[0],recipient=(int)ids[1];long challenge=ids[2];
        var pool=Executors.newFixedThreadPool(2);var start=new CountDownLatch(1);
        try {
            Callable<Void> task=()->{start.await();tx.executeWithoutResult(status->notifications.challenge(NotificationType.CHALLENGE_RECEIVED,recipient,sender,challenge));return null;};
            var first=pool.submit(task);var second=pool.submit(task);start.countDown();first.get(20,TimeUnit.SECONDS);second.get(20,TimeUnit.SECONDS);
            assertEquals(1,count(recipient,NotificationType.CHALLENGE_RECEIVED,challenge,null));
            long notification=one(recipient,NotificationType.CHALLENGE_RECEIVED,challenge,null).id();
            var read1=pool.submit(()->notifications.setRead(recipient,notification,true));
            var read2=pool.submit(()->notifications.setRead(recipient,notification,true));
            read1.get(20,TimeUnit.SECONDS);read2.get(20,TimeUnit.SECONDS);
            assertNotNull(one(recipient,NotificationType.CHALLENGE_RECEIVED,challenge,null).readAt());
            assertEquals(0,notifications.unreadCount(recipient).count());
        } finally {
            pool.shutdownNow();pool.awaitTermination(20,TimeUnit.SECONDS);
            tx.executeWithoutResult(status->{accounts.delete(users.findById(sender).orElseThrow());accounts.delete(users.findById(recipient).orElseThrow());});
        }
    }
}
