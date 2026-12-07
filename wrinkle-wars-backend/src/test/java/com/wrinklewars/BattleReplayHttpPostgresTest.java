package com.wrinklewars;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.engine.BaseGameEngine;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.AuthService;
import java.time.Instant;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Verifies participant-only battle progress and structured persisted replays. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class BattleReplayHttpPostgresTest {
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired DeckRepository decks;
    @Autowired ChallengeRepository challenges;
    @Autowired ActiveBattleRepository battles;
    @Autowired ObjectMapper json;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(){String k="be93_"+UUID.randomUUID().toString().replace("-","");return auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private Challenge pending(UserAccount a,UserAccount b){var d=decks.findByUserIdOrderByUpdatedAtDesc(a.getId()).getFirst();return challenges.saveAndFlush(new Challenge(a.getId(),b.getId(),d.getId(),d.getGameModeId(),Instant.now().plusSeconds(3600)));}
    private Challenge complete(Challenge c,Instant start,int count,int houseA,int houseB,Integer winner,String reason,String log){
        c.setAcceptedAt(start);c.setCompletedAt(start.plusMillis(count*500L));c.setSeed(42L);c.setEngineVersion("base-1");c.setResultJson(log);c.setTotalTurns((short)count);c.setChallengerHousePoints((short)houseA);c.setOpponentHousePoints((short)houseB);c.setWinnerId(winner);c.setEndReason(reason);c.setStatus("COMPLETED");return challenges.saveAndFlush(c);
    }
    private String log(int count)throws Exception{
        var turns=new ArrayList<Map<String,Object>>();
        for(int i=1;i<=count;i++){
            var round=Map.of("playerCard","A"+i,"opponentCard","B"+i,"playerId",1,"opponentId",2,"playerAttack",4,"opponentAttack",3,"playerHp",2,"opponentHp",0);
            turns.add(Map.of("turn",i,"rounds",List.of(round),"playerHousePoints",20,"opponentHousePoints",19,"damageToPlayerHouse",0,"damageToOpponentHouse",i==1?1:0));
        }
        return json.writeValueAsString(Map.of("seed",42L,"turns",turns));
    }
    private ActiveBattle active(Challenge c,Instant start,int count,String log,Integer winner){return battles.saveAndFlush(new ActiveBattle(c.getId(),start,count,42L,20,19,"DECK_EXHAUSTED",winner,log));}
    private String progress(Challenge c){return "/api/challenges/"+c.getId()+"/progress";}
    private String match(Challenge c){return "/api/matches/"+c.getId();}
    private JsonNode read(String path,UserAccount u)throws Exception{return json.readTree(mvc.perform(get(path).session(session(u))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    private ResultActions problem(ResultActions r,int code)throws Exception{return r.andExpect(status().is(code)).andExpect(content().contentTypeCompatibleWith("application/problem+json")).andExpect(jsonPath("$.status").value(code));}
    private void noFinal(JsonNode p){assertEquals("IN_PROGRESS",p.path("status").asText());for(String field:List.of("outcome","winnerId","reason","seed","replay","historyJson"))assertFalse(p.has(field),field);}
    @Test void missingPrivateAndUnfinishedResourcesReturnCorrectProblems()throws Exception{
        var a=player();var b=player();var outsider=player();var c=pending(a,b);
        problem(mvc.perform(get(match(c))),401);problem(mvc.perform(get(progress(c))),401);
        problem(mvc.perform(get("/api/matches/9223372036854775807").session(session(a))),404).andExpect(jsonPath("$.detail").value("Partita non trovata"));
        problem(mvc.perform(get("/api/challenges/9223372036854775807/progress").session(session(a))),404);
        problem(mvc.perform(get(match(c)).session(session(outsider))),403);problem(mvc.perform(get(progress(c)).session(session(outsider))),403);
        problem(mvc.perform(get(match(c)).session(session(a))),409);problem(mvc.perform(get(progress(c)).session(session(b))),409);
    }
    @Test void beforeFirstTurnNeitherSideSeesPrecomputedResult()throws Exception{
        var a=player();var b=player();var c=pending(a,b);Instant start=Instant.now().truncatedTo(ChronoUnit.SECONDS).plusSeconds(60);active(c,start,2,log(2),a.getId());
        for(var viewer:List.of(a,b)){var p=read(progress(c),viewer);noFinal(p);assertEquals(0,p.path("visibleTurns").asInt());assertEquals(0,p.path("turns").size());assertEquals(2,p.path("totalTurns").asInt());assertEquals(20,p.path("myHouse").asInt());assertEquals(20,p.path("otherHouse").asInt());assertEquals(start,Instant.parse(p.path("startedAt").asText()));assertEquals(start.plusSeconds(1),Instant.parse(p.path("finishesAt").asText()));}
        assertEquals("IN_PROGRESS",read("/api/challenges/"+c.getId(),a).path("status").asText());assertEquals("PENDING",challenges.findById(c.getId()).orElseThrow().getStatus());
    }
    private void assertPrefix(JsonNode p,JsonNode full,Instant before,Instant after,boolean first)throws Exception{
        noFinal(p);int visible=p.path("visibleTurns").asInt();assertEquals(visible,p.path("turns").size());assertEquals(40,p.path("totalTurns").asInt());
        Instant start=Instant.parse(p.path("startedAt").asText());long min=Math.max(0,Duration.between(start,before).toMillis()/500),max=Math.max(0,Duration.between(start,after).toMillis()/500);
        // PostgreSQL may round the stored instant to microseconds; tolerate one boundary turn only.
        assertTrue(visible>=Math.max(0,Math.min(40,min)-1));assertTrue(visible<=Math.min(40,max+1));assertTrue(visible>0);
        for(int i=0;i<visible;i++)assertEquals(full.get(i),p.path("turns").get(i));
        assertEquals(first,p.path("isChallenger").asBoolean());assertEquals(first?20:19,p.path("myHouse").asInt());assertEquals(first?19:20,p.path("otherHouse").asInt());
    }
    @Test void elapsedProgressUsesCanonicalPrefixAndViewerHouseOrientation()throws Exception{
        var a=player();var b=player();var c=pending(a,b);String log=log(40);var full=json.readTree(log).path("turns");active(c,Instant.now().minusMillis(1100),40,log,a.getId());
        Instant before=Instant.now();var p=read(progress(c),a);Instant after=Instant.now();assertPrefix(p,full,before,after,true);
        before=Instant.now();var q=read(progress(c),b);after=Instant.now();assertPrefix(q,full,before,after,false);
        assertTrue(p.path("visibleTurns").asInt()<40 || Duration.between(Instant.parse(p.path("startedAt").asText()),after).toMillis()>=20000,"Unexpected future turns");
    }
    @Test void elapsedClockAloneDoesNotPublishResultBeforeSettlement()throws Exception{
        var a=player();var b=player();var c=pending(a,b);active(c,Instant.now().minusSeconds(10),2,log(2),a.getId());var p=read(progress(c),a);noFinal(p);assertEquals(2,p.path("visibleTurns").asInt());problem(mvc.perform(get(match(c)).session(session(a))),409);
    }
    @Test void completedProgressAndChallengeExposeDistinctExistingStatuses()throws Exception{
        var a=player();var b=player();var c=pending(a,b);Instant start=c.getCreatedAt().plusSeconds(1);String log=log(2);complete(c,start,2,20,19,a.getId(),"DECK_EXHAUSTED",log);active(c,start,2,log,a.getId());
        var p=read(progress(c),a);var q=read(progress(c),b);assertEquals("COMPLETED",p.path("status").asText());assertEquals("ACCEPTED",read("/api/challenges/"+c.getId(),a).path("status").asText());assertEquals("COMPLETED",challenges.findById(c.getId()).orElseThrow().getStatus());
        assertEquals("VITTORIA",p.path("outcome").asText());assertEquals("SCONFITTA",q.path("outcome").asText());assertEquals(a.getId().intValue(),p.path("winnerId").asInt());assertEquals("DECK_EXHAUSTED",q.path("reason").asText());assertEquals(2,p.path("visibleTurns").asInt());assertEquals(p.path("turns"),q.path("turns"));
    }
    @Test void completedReplayAddsTypedMetadataAndPreservesCanonicalTurnsAndLegacyString()throws Exception{
        var a=player();var b=player();var c=pending(a,b);Instant start=c.getCreatedAt().truncatedTo(ChronoUnit.SECONDS).plusSeconds(1);String log=log(2);complete(c,start,2,20,19,a.getId(),"DECK_EXHAUSTED",log);
        var p=read(match(c),a);var q=read(match(c),b);var replay=p.path("replay");assertTrue(replay.isObject());assertEquals(42L,replay.path("seed").asLong());assertEquals("base-1",replay.path("engineVersion").asText());assertEquals(start,Instant.parse(replay.path("startedAt").asText()));assertEquals(start.plusSeconds(1),Instant.parse(replay.path("completedAt").asText()));assertEquals(replay.path("completedAt"),p.path("createdAt"));assertEquals(json.readTree(log).path("turns"),replay.path("turns"));assertEquals(replay,q.path("replay"));assertEquals(2,p.path("turns").asInt());assertTrue(p.path("historyJson").isTextual());assertEquals(json.readTree(log),json.readTree(p.path("historyJson").asText()));
        assertTrue(p.path("isChallenger").asBoolean());assertFalse(q.path("isChallenger").asBoolean());assertEquals(20,p.path("playerHousePoints").asInt());assertEquals(19,q.path("playerHousePoints").asInt());assertEquals("SCONFITTA",q.path("outcome").asText());assertEquals(json.readTree(log),json.readTree(challenges.findById(c.getId()).orElseThrow().getResultJson()));
    }
    @Test void legacyReplayDoesNotInventMissingRoundOrTurnFields()throws Exception{
        var a=player();var b=player();var c=pending(a,b);String log="{\"seed\":42,\"turns\":[{\"turn\":1,\"rounds\":[{\"playerCard\":\"A\"}]}]}";complete(c,c.getCreatedAt(),1,20,20,null,"DECK_EXHAUSTED",log);var p=read(match(c),a);assertEquals(json.readTree(log).path("turns"),p.path("replay").path("turns"));assertTrue(p.path("winnerId").isNull());assertEquals("PAREGGIO",p.path("outcome").asText());
    }
    @Test void erasedOpponentWinnerRemainsDefeatAndNoIdentifierIsRestored()throws Exception{
        var a=player();var b=player();var c=pending(a,b);complete(c,c.getCreatedAt(),2,19,20,b.getId(),"DECK_EXHAUSTED",log(2));c.setOpponentId(null);c.setWinnerId(null);var f=Challenge.class.getDeclaredField("deletedWinner");f.setAccessible(true);f.set(c,true);challenges.saveAndFlush(c);
        var p=read(match(c),a);assertEquals("Account eliminato",p.path("opponentName").asText());assertEquals("SCONFITTA",p.path("outcome").asText());assertTrue(p.path("winnerId").isNull());assertFalse(p.path("replay").has("winnerId"));problem(mvc.perform(get(match(c)).session(session(b))),403);
    }
    @Test void engineGeneratedReplayPreservesAllKnownRoundAndTurnFields()throws Exception{
        var a=player();var b=player();var c=pending(a,b);var outcome=BaseGameEngine.play(List.of(new BaseGameEngine.Fighter(1,"A","WISE",4,4)),List.of(new BaseGameEngine.Fighter(2,"B","GRUMBLERS",2,3)),42L);String log=json.writeValueAsString(Map.of("seed",42L,"turns",outcome.history()));Integer winner=outcome.winner()==null?null:outcome.winner()==0?a.getId():b.getId();complete(c,c.getCreatedAt(),outcome.turns(),outcome.houseA(),outcome.houseB(),winner,outcome.reason(),log);var p=read(match(c),a);assertEquals(json.readTree(log).path("turns"),p.path("replay").path("turns"));assertEquals(outcome.turns(),p.path("turns").asInt());
    }
    @Test void openApiDescribesStructuredReplayAndExistingProblemCodes()throws Exception{
        var spec=json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());var schemas=spec.path("components").path("schemas");var match=schemas.path("MatchResponse").path("properties");assertTrue(match.has("replay"));assertTrue(match.path("historyJson").path("deprecated").asBoolean());var replay=schemas.path("BattleReplay").path("properties");for(String name:List.of("seed","engineVersion","startedAt","completedAt","turns"))assertTrue(replay.has(name),name);assertEquals("date-time",replay.path("startedAt").path("format").asText());assertEquals("#/components/schemas/BattleTurn",replay.path("turns").path("items").path("$ref").asText());assertTrue(schemas.path("BattleRound").path("properties").has("playerHp"));assertFalse(schemas.path("RunningBattleProgress").path("properties").has("outcome"));
        for(String path:List.of("/api/matches/{id}","/api/challenges/{id}/progress"))for(String code:List.of("401","403","404","409"))assertTrue(spec.path("paths").path(path).path("get").path("responses").path(code).path("content").has("application/problem+json"),path+" "+code);
    }
}
