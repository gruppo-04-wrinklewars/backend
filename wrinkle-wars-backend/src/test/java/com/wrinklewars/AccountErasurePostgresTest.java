package com.wrinklewars;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** Checks hard account erasure, removal of personal references and preservation of surviving match history on disposable PostgreSQL. */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named="WW_ERASURE_DB_TEST",matches="true")
class AccountErasurePostgresTest {
    @Autowired AuthService auth;
    @Autowired AccountService accounts;
    @Autowired SocialService social;
    @Autowired GameService game;
    @Autowired UserAccountRepository users;
    @Autowired DeckRepository decks;
    @Autowired CardInstanceRepository instances;
    @Autowired ChallengeRepository challenges;
    @Autowired ActiveBattleRepository activeBattles;
    @Autowired TradeRepository trades;
    @Autowired EntityManager em;
    @Autowired BackofficeAuditLogRepository audit;
    @Autowired SupportMessageRepository tickets;
    @Autowired TicketReplyRepository replies;

    private UserAccount register() {
        String key="test_"+UUID.randomUUID().toString().replace("-","");
        return auth.register(key+"@example.org",key,"Test","Player","TestPassword123!");
    }
    private Deck deck(UserAccount user){return decks.findByUserIdOrderByUpdatedAtDesc(user.getId()).getFirst();}
    private Long spare(UserAccount user) {
        int model=instances.findByUserId(user.getId()).getFirst().getCardId();
        return instances.saveAndFlush(new CardInstance(user.getId(),model)).getId();
    }
    private Challenge completed(UserAccount survivor,UserAccount erased) {
        Deck d=deck(survivor);
        Challenge c=new Challenge(survivor.getId(),erased.getId(),d.getId(),d.getGameModeId(),Instant.now().plusSeconds(3600));
        c.setAcceptedAt(c.getCreatedAt());c.setCompletedAt(Instant.now());c.setStatus("COMPLETED");
        c.setWinnerId(erased.getId());c.setSeed(42L);c.setEngineVersion("base-1");
        c.setResultJson("{\"seed\":42,\"turns\":[]}");c.setTotalTurns((short)1);
        c.setChallengerHousePoints((short)0);c.setOpponentHousePoints((short)20);c.setEndReason("HOUSE_POINTS_ZERO");
        return challenges.saveAndFlush(c);
    }
    private long count(String table,String column,int id) {
        return ((Number)em.createNativeQuery("SELECT count(*) FROM "+table+" WHERE "+column+"=:id").setParameter("id",id).getSingleResult()).longValue();
    }
    @Test void erasesUserAndResourcesCancelsRequestsAndPreservesSurvivorHistory() {
        UserAccount survivor=register(),erased=register();int keep=survivor.getId(),remove=erased.getId();
        em.persist(new PrivacyAcceptance(remove,"legacy-test-version"));
        em.flush();
        assertEquals(1,count("privacy_acceptances","user_id",remove));
        long first=completed(survivor,erased).getId(),second=completed(survivor,erased).getId();
        long pending=social.sendChallenge(keep,remove,deck(survivor).getId()).id();
        Long spareKeep=spare(survivor),spareErase=spare(erased);
        int requestedModel=instances.findById(spareErase).orElseThrow().getCardId();
        long trade=social.sendTrade(keep,remove,spareKeep,requestedModel).id();
        assertEquals("AVAILABLE",instances.findById(spareErase).orElseThrow().getStatus());
        assertEquals(1,game.usedSlotsToday(keep));
        accounts.delete(erased);
        assertFalse(users.existsById(remove));
        for(String table:java.util.List.of("decks","card_instances","pack_purchases","credit_transactions","cookie_preferences","privacy_acceptances","consent_history","challenge_card_snapshots","user_daily_access"))assertEquals(0,count(table,"user_id",remove),table);
        assertEquals("CANCELLED",challenges.findById(pending).orElseThrow().getStatus());
        assertEquals("CANCELLED",trades.findById(trade).orElseThrow().getStatus());
        assertEquals("AVAILABLE",instances.findById(spareKeep).orElseThrow().getStatus());
        assertFalse(instances.existsById(spareErase));
        var tradeHistory=social.response(trades.findById(trade).orElseThrow(),keep);
        assertNull(tradeHistory.recipientId());assertEquals("Account eliminato",tradeHistory.recipientName());
        assertEquals(requestedModel,tradeHistory.requestedCardId());
        for(long id:new long[]{first,second}) {
            Challenge c=challenges.findById(id).orElseThrow();assertNull(c.getOpponentId());assertNull(c.getWinnerId());
            assertEquals("Account eliminato",game.match(keep,c).get("opponentName"));
            assertEquals("SCONFITTA",game.match(keep,c).get("outcome"));
        }
        assertEquals(1,game.usedSlotsToday(keep));
        assertTrue(users.existsById(keep));
    }
    @Test void activeBattleSettlesAfterWinnerHasBeenPhysicallyDeleted() {
        UserAccount survivor=register(),erased=register();int keep=survivor.getId(),remove=erased.getId();
        Deck d=deck(survivor);Challenge c=new Challenge(keep,remove,d.getId(),d.getGameModeId(),Instant.now().plusSeconds(3600));
        Instant start=Instant.now().minusSeconds(10);c.setCreatedAt(start.minusSeconds(1));c.setAcceptedAt(start);
        c=challenges.saveAndFlush(c);long id=c.getId();
        activeBattles.saveAndFlush(new ActiveBattle(id,start,1,42,0,20,"HOUSE_POINTS_ZERO",remove,"{\"seed\":42,\"turns\":[{\"playerHousePoints\":0,\"opponentHousePoints\":20}]}"));
        accounts.delete(erased);
        assertFalse(users.existsById(remove));assertTrue(game.isRunning(id));
        game.completeDueBattles();
        Challenge completed=challenges.findById(id).orElseThrow();assertEquals("COMPLETED",completed.getStatus());
        assertEquals("SCONFITTA",game.match(keep,completed).get("outcome"));
        assertEquals("Account eliminato",game.match(keep,completed).get("opponentName"));
        assertEquals(0,users.findById(keep).orElseThrow().getCreditBalance());
    }
    @Test void erasesPersonalAuditAndTicketReferences() {
        UserAccount survivor=register(),erased=register();int keep=survivor.getId(),remove=erased.getId();
        String mail=erased.getEmail();
        SupportMessage ticket=tickets.saveAndFlush(new SupportMessage(remove,"SUPPORT","Test",mail,"Erasure test","Message"));
        replies.saveAndFlush(new TicketReply(ticket.getId(),keep,"Reply"));
        Long ticketId=ticket.getId();
        Long direct=audit.saveAndFlush(new BackofficeAuditLog(keep,"UPDATE","users",String.valueOf(remove),"{}")).getId();
        Long indirect=audit.saveAndFlush(new BackofficeAuditLog(keep,"UPDATE","support_messages",String.valueOf(ticketId),"{}")).getId();
        Long identity=audit.saveAndFlush(new BackofficeAuditLog(keep,"UPDATE","static_pages","test","{\"email\":\""+mail+"\"}")).getId();
        Long retained=audit.saveAndFlush(new BackofficeAuditLog(keep,"UPDATE","static_pages","unrelated","{}")).getId();
        accounts.delete(erased);
        assertFalse(users.existsById(remove));assertFalse(tickets.existsById(ticketId));
        assertTrue(replies.findByTicketIdOrderByCreatedAtAsc(ticketId).isEmpty());
        for(Long id:java.util.List.of(direct,indirect,identity))assertFalse(audit.existsById(id));
        assertTrue(audit.existsById(retained));
        for(String col:java.util.List.of("challenger_id","opponent_id","winner_id"))assertEquals(0,count("challenges",col,remove));
        for(String col:java.util.List.of("sender_id","recipient_id"))assertEquals(0,count("trades",col,remove));
        assertEquals(0,count("credit_transactions","opponent_id",remove));
        assertEquals(0,count("card_transfer_history","previous_owner_id",remove));
        assertEquals(0,count("card_transfer_history","new_owner_id",remove));
    }
}
