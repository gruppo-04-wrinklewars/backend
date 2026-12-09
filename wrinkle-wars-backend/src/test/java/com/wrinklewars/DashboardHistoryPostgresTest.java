package com.wrinklewars;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import com.wrinklewars.security.SessionIdentityService;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.*;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises real PostgreSQL projections, ownership, paging, erased accounts and complete statistics. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class DashboardHistoryPostgresTest {
    @Autowired AuthService auth;
    @Autowired AccountService accounts;
    @Autowired GameService game;
    @Autowired UserAccountRepository users;
    @Autowired DeckRepository decks;
    @Autowired ChallengeRepository challenges;
    @Autowired TradeRepository trades;
    @Autowired OfferedTradeCardRepository offers;
    @Autowired RequestedTradeCardRepository requests;
    @Autowired CardInstanceRepository instances;
    @Autowired CardCatalogRepository catalog;
    @Autowired EntityManager em;
    @Autowired ObjectMapper json;
    @Autowired WebApplicationContext context;
    MockMvc mvc;
    private static final Instant FIXED=Instant.parse("2026-01-15T10:00:00Z");
    private static final String LOG="{\"seed\":42,\"turns\":[]}";
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(){String k="be88b_"+UUID.randomUUID().toString().replace("-","");return auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private Deck deck(UserAccount u){return decks.findByUserIdOrderByUpdatedAtDesc(u.getId()).getFirst();}
    private Challenge pending(UserAccount a,UserAccount b){var d=deck(a);return challenges.saveAndFlush(new Challenge(a.getId(),b.getId(),d.getId(),d.getGameModeId(),Instant.now().plusSeconds(3600)));}
    private Challenge finished(UserAccount a,UserAccount b,Instant end,Integer winner){
        var d=deck(a);var c=new Challenge(a.getId(),b.getId(),d.getId(),d.getGameModeId(),end.plusSeconds(3600));
        c.setCreatedAt(end.minusSeconds(30));c.setAcceptedAt(end.minusSeconds(10));c.setCompletedAt(end);c.setStatus("COMPLETED");
        c.setSeed(42L);c.setEngineVersion("base-1");c.setResultJson(LOG);c.setTotalTurns((short)2);
        c.setChallengerHousePoints((short)(winner==null?20:Objects.equals(winner,a.getId())?20:12));
        c.setOpponentHousePoints((short)(winner==null?20:Objects.equals(winner,b.getId())?20:12));
        c.setWinnerId(winner);c.setEndReason("DECK_EXHAUSTED");return challenges.saveAndFlush(c);
    }
    private Trade trade(UserAccount a,UserAccount b,Instant created,String state){
        var t=new Trade(a.getId(),b.getId(),created.plusSeconds(3600));t.setCreatedAt(created);t.setStatus(state);
        if("ACCEPTED".equals(state)){t.setAcceptedAt(created.plusSeconds(10));t.setCompletedAt(created.plusSeconds(10));}
        return trades.saveAndFlush(t);
    }
    private JsonNode read(String path,MockHttpSession s) throws Exception {
        return json.readTree(mvc.perform(get(path).session(s)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
    private List<Long> ids(JsonNode rows){var out=new ArrayList<Long>();for(var row:rows)out.add(row.path("id").asLong());return out;}
    @Test void newAccountHasEmptyCanonicalAndCompatibilityLists() throws Exception {
        var a=player();var s=session(a);var d=read("/api/dashboard",s);
        for(String key:List.of("latestBattles","latestTrades","matches","trades")){assertTrue(d.path(key).isArray(),key);assertEquals(0,d.path(key).size(),key);}
        assertEquals(3,d.path("unopenedPacks").asInt());assertFalse(d.has("packsToOpen"));
        assertEquals(0,read("/api/battles/history",s).size());assertEquals(0,read("/api/trades",s).size());
    }
    @Test void completionOrderAndIdTieBreakWithParticipantRelativeFields() throws Exception {
        var a=player();var b=player();var s=session(a);
        var older=finished(a,b,FIXED,a.getId());var tied1=finished(b,a,FIXED.plusSeconds(60),a.getId());var tied2=finished(a,b,FIXED.plusSeconds(60),b.getId());
        // Force creation order to disagree with completion order.
        tied2.setCreatedAt(FIXED.minusSeconds(120));challenges.saveAndFlush(tied2);
        var rows=read("/api/battles/history",s);assertEquals(List.of(tied2.getId(),tied1.getId(),older.getId()),ids(rows));
        var win=rows.get(1);assertEquals("VITTORIA",win.path("outcome").asText());assertFalse(win.path("isChallenger").asBoolean());
        assertEquals(20,win.path("playerHousePoints").asInt());assertEquals(12,win.path("opponentHousePoints").asInt());
        assertEquals(b.getId().intValue(),win.path("opponentId").asInt());assertEquals(b.getUsername(),win.path("opponentName").asText());
        assertEquals(tied1.getCompletedAt(),Instant.parse(win.path("createdAt").asText()));assertEquals("BASE",win.path("mode").asText());
    }
    @Test void battlePagingExcludesPendingAndStrangersAndReplay() throws Exception {
        var a=player();var b=player();var outsider=player();var expected=new ArrayList<Long>();
        for(int i=0;i<23;i++)expected.add(finished(a,b,FIXED.plusSeconds(i),null).getId());
        pending(a,b);finished(outsider,b,FIXED.plusSeconds(90),null);Collections.reverse(expected);var s=session(a);
        var first=read("/api/battles/history",s);assertEquals(expected.subList(0,20),ids(first));
        assertEquals(expected.subList(20,23),ids(read("/api/battles/history?page=1",s)));
        assertEquals(0,read("/api/battles/history?page=2",s).size());assertEquals(expected,ids(read("/api/battles/history?limit=100",s)));
        mvc.perform(get("/api/matches").session(s)).andExpect(status().isNotFound());
        for(var row:first){assertFalse(row.has("seed"));assertFalse(row.has("historyJson"));assertEquals("PAREGGIO",row.path("outcome").asText());}
    }
    @Test void boundsAndAuthenticationAreEnforced() throws Exception {
        var s=session(player());
        for(String path:List.of("/api/battles/history","/api/trades")){
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            for(String suffix:List.of("?limit=0","?limit=101","?page=-1","?page=2147483647&limit=100","?limit=x"))
                mvc.perform(get(path+suffix).session(s)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        }
    }
    @Test void profileCountsAllCompletedWinsAndDistinctModelsNotPageSize() throws Exception {
        var a=player();var b=player();var other=player();
        for(int i=0;i<25;i++)finished(a,b,FIXED.plusSeconds(i),i<13?a.getId():b.getId());
        pending(a,b);finished(other,b,FIXED.plusSeconds(100),other.getId());
        int model=instances.findByUserId(a.getId()).getFirst().getCardId();instances.saveAndFlush(new CardInstance(a.getId(),model));
        mvc.perform(get("/api/profile/stats").session(session(a))).andExpect(status().isOk())
            .andExpect(jsonPath("$.matches").value(25)).andExpect(jsonPath("$.wins").value(13))
            .andExpect(jsonPath("$.uniqueCards").value(15)).andExpect(jsonPath("$.catalogSize").value((int)catalog.count()));
    }
    @Test void tradePagingUsesCreationAndIdAndParticipantScope() throws Exception {
        var a=player();var b=player();var c=player();var expected=new ArrayList<Long>();
        for(int i=0;i<22;i++)expected.add(trade(i%2==0?a:b,i%2==0?b:a,FIXED.plusSeconds(i/2),i%2==0?"ACCEPTED":"DECLINED").getId());
        trade(b,c,FIXED.plusSeconds(100),"CANCELLED");Collections.reverse(expected);var s=session(a);
        assertEquals(expected.subList(0,20),ids(read("/api/trades",s)));
        assertEquals(expected.subList(20,22),ids(read("/api/trades?page=1",s)));
        assertEquals(0,read("/api/trades?page=2",s).size());assertEquals(expected,ids(read("/api/trades?limit=100",s)));
    }
    @Test void dashboardUsesExactlyFiveAndSameCanonicalTradeDto() throws Exception {
        var a=player();var b=player();var s=session(a);
        for(int i=0;i<7;i++){finished(a,b,FIXED.plusSeconds(i),a.getId());trade(a,b,FIXED.plusSeconds(i),"DECLINED");}
        var d=read("/api/dashboard",s);var battles=read("/api/battles/history?limit=5",s);var history=read("/api/trades?limit=5",s);
        assertEquals(5,battles.size());assertEquals(5,history.size());assertEquals(battles,d.path("latestBattles"));assertEquals(battles,d.path("matches"));
        assertEquals(history,d.path("latestTrades"));assertEquals(ids(history),ids(d.path("trades")));assertEquals(8,d.path("trades").get(0).size());
        assertFalse(d.path("latestBattles").get(0).has("seed"));assertFalse(d.path("latestBattles").get(0).has("historyJson"));
    }
    @Test void tradePhysicalIdsRemainOwnerOnlyAndDetailIsPrivate() throws Exception {
        var a=player();var b=player();var outsider=player();var t=trade(a,b,Instant.now().minusSeconds(10),"PENDING");
        var offered=instances.findByUserId(a.getId()).getFirst();var requested=instances.findByUserId(b.getId()).getFirst();
        offered.setStatus("LOCKED_TRADE");instances.saveAndFlush(offered);offers.saveAndFlush(new OfferedTradeCard(t.getId(),offered.getId()));
        requests.saveAndFlush(new RequestedTradeCard(t.getId(),requested.getCardId(),(short)1));
        var sa=session(a);var sb=session(b);var fromA=read("/api/dashboard",sa).path("latestTrades").get(0);var fromB=read("/api/dashboard",sb).path("latestTrades").get(0);
        assertEquals(offered.getId().longValue(),fromA.path("offeredCardId").asLong());assertEquals(requested.getCardId().intValue(),fromA.path("requestedCardId").asInt());
        assertTrue(fromB.path("offeredCardId").isNull());assertEquals(fromA,read("/api/trades/"+t.getId(),sa));assertEquals(fromB,read("/api/trades/"+t.getId(),sb));
        mvc.perform(get("/api/trades/"+t.getId()).session(session(outsider))).andExpect(status().isForbidden());
    }
    @Test void deletedWinnerStaysLossAndSharedIdsAreNull() throws Exception {
        var a=player();var b=player();var s=session(a);int erased=b.getId();
        var c=finished(a,b,FIXED,b.getId());var t=trade(a,b,FIXED,"ACCEPTED");
        accounts.delete(b);em.flush();em.clear();assertFalse(users.existsById(erased));
        var rows=read("/api/battles/history",s);var row=rows.get(0);assertEquals(c.getId().longValue(),row.path("id").asLong());
        assertTrue(row.path("opponentId").isNull());assertTrue(row.path("winnerId").isNull());assertEquals("Account eliminato",row.path("opponentName").asText());assertEquals("SCONFITTA",row.path("outcome").asText());
        mvc.perform(get("/api/trades/"+t.getId()).session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.recipientId").value(nullValue())).andExpect(jsonPath("$.recipientName").value("Account eliminato"));
        mvc.perform(get("/api/challenges/"+c.getId()).session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.challengedId").value(nullValue())).andExpect(jsonPath("$.opponentName").value("Account eliminato"));
        mvc.perform(get("/api/profile/stats").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.matches").value(1)).andExpect(jsonPath("$.wins").value(0));
    }
    @Test void deactivatedNicknamePreservedAndReplayDetailStillAuthorized() throws Exception {
        var a=player();var b=player();var other=player();var c=finished(a,b,FIXED,a.getId());var t=trade(b,a,FIXED,"DECLINED");
        b.setActive(false);b.setDeactivatedAt(Instant.now());users.saveAndFlush(b);var s=session(a);
        var row=read("/api/battles/history",s).get(0);assertEquals(b.getId().intValue(),row.path("opponentId").asInt());assertEquals(b.getUsername(),row.path("opponentName").asText());
        assertEquals(b.getUsername(),read("/api/trades/"+t.getId(),s).path("senderName").asText());
        var detail=read("/api/matches/"+c.getId(),s);assertEquals(42,detail.path("seed").asInt());assertTrue(detail.path("historyJson").isTextual());assertTrue(detail.path("replay").isObject());assertTrue(detail.path("replay").path("turns").isArray());
        mvc.perform(get("/api/matches/"+c.getId()).session(session(other))).andExpect(status().isForbidden());
        mvc.perform(get("/api/matches/"+pending(a,other).getId()).session(s)).andExpect(status().isConflict());
    }
    @Test void rewardSlotsUseOnlyRomeDayDistinctOpponentsIncludingErased() {
        var a=player();var b=player();var c=player();var d=player();var start=LocalDate.now(EconomyService.ROMA).atStartOfDay(EconomyService.ROMA).toInstant();
        finished(a,b,start.plusSeconds(1),a.getId());finished(b,a,start.plusSeconds(2),b.getId());finished(a,c,start.plusSeconds(3),null);finished(a,d,start.minusSeconds(1),null);
        assertEquals(2,game.usedSlotsToday(a.getId()));accounts.delete(b);em.flush();em.clear();assertEquals(2,game.usedSlotsToday(a.getId()));
    }
    @Test void projectionLoadsNoEntitiesAndSwaggerDocumentsSummaryAndBounds() throws Exception {
        var a=player();var b=player();finished(a,b,FIXED,null);int uid=a.getId();em.flush();em.clear();
        var stats=em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();boolean enabled=stats.isStatisticsEnabled();
        try{stats.setStatisticsEnabled(true);stats.clear();assertEquals(1,game.history(uid,0,20).size());assertEquals(0,stats.getEntityLoadCount());}
        finally{stats.clear();stats.setStatisticsEnabled(enabled);}
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath("$.components.schemas.BattleSummary.properties.opponentId").exists())
            .andExpect(jsonPath("$.components.schemas.BattleSummary.properties.seed").doesNotExist()).andExpect(jsonPath("$.components.schemas.BattleSummary.properties.historyJson").doesNotExist())
            .andExpect(jsonPath("$.components.schemas.DashboardResponse.properties.latestBattles").exists()).andExpect(jsonPath("$.components.schemas.DashboardResponse.properties.latestTrades").exists())
            .andExpect(jsonPath("$.paths['/api/battles/history'].get.responses['400']").exists());
    }
}
