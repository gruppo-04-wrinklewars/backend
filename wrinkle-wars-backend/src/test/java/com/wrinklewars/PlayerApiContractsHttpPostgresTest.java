package com.wrinklewars;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises public and player HTTP contracts, localized errors, and generated API schemas on disposable PostgreSQL. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class PlayerApiContractsHttpPostgresTest {
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired DeckRepository decks;
    @Autowired CardPackRepository packs;
    @Autowired ChallengeRepository challenges;
    @Autowired ActiveBattleRepository battles;
    @Autowired TradeRepository trades;
    @Autowired ObjectMapper json;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(){String k="be84_"+UUID.randomUUID().toString().replace("-","");return auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private Deck deck(UserAccount u){return decks.findByUserIdOrderByUpdatedAtDesc(u.getId()).getFirst();}
    private Challenge pending(UserAccount a,UserAccount b){var d=deck(a);return challenges.saveAndFlush(new Challenge(a.getId(),b.getId(),d.getId(),d.getGameModeId(),Instant.now().plusSeconds(3600)));}
    private static final String LOG="{\"seed\":42,\"turns\":[{\"turn\":1,\"rounds\":[{\"playerCard\":\"A\",\"opponentCard\":\"B\",\"playerId\":1,\"opponentId\":2,\"playerAttack\":2,\"opponentAttack\":2,\"playerHp\":0,\"opponentHp\":0}],\"playerHousePoints\":20,\"opponentHousePoints\":20,\"damageToPlayerHouse\":0,\"damageToOpponentHouse\":0}]}";
    private Challenge completed(UserAccount a,UserAccount b){var t=pending(a,b);t.setAcceptedAt(t.getCreatedAt());t.setCompletedAt(Instant.now());t.setSeed(42L);t.setEngineVersion("base-1");t.setResultJson(LOG);t.setTotalTurns((short)1);t.setChallengerHousePoints((short)20);t.setOpponentHousePoints((short)20);t.setEndReason("DECK_EXHAUSTED");t.setStatus("COMPLETED");return challenges.saveAndFlush(t);}
    private void problem(ResultActions result,int code) throws Exception {result.andExpect(status().is(code)).andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.status").value(code)).andExpect(jsonPath("$.type").value("about:blank"))
        .andExpect(jsonPath("$.title").isString()).andExpect(jsonPath("$.detail").isString());}
    @Test void profileSummariesAndDeckValidationKeepStableFields() throws Exception {
        var u=player();var s=session(u);
        mvc.perform(get("/api/credits").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(3))).andExpect(jsonPath("$.maxRewardedMatches").value(3));
        mvc.perform(get("/api/streak").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(1))).andExpect(jsonPath("$.streak").isNumber());
        mvc.perform(get("/api/profile/stats").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(4))).andExpect(jsonPath("$.matches").value(0)).andExpect(jsonPath("$.uniqueCards").value(15));
        mvc.perform(get("/api/dashboard").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(13))).andExpect(jsonPath("$.weeklyAccess.days",hasSize(7))).andExpect(jsonPath("$.unopenedPacks").value(3)).andExpect(jsonPath("$.user.id").value(u.getId())).andExpect(jsonPath("$.bestStreak").value(1)).andExpect(jsonPath("$.dailyCredits").value(0)).andExpect(jsonPath("$.maxRewardedMatches").value(3));
        mvc.perform(post("/api/decks/validate").session(s).with(csrf()).contentType("application/json").content("{\"cardIds\":[]}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(6))).andExpect(jsonPath("$.valid").value(false)).andExpect(jsonPath("$.errors").isArray());
    }
    @Test void catalogAndModesKeepExistingTechnicalValues() throws Exception {
        mvc.perform(get("/api/game-modes")).andExpect(status().isOk()).andExpect(jsonPath("$[0].code").value("BASE")).andExpect(jsonPath("$[1].code").value("AILMENTS")).andExpect(jsonPath("$[1].enabled").value(false));
        var rows=json.readTree(mvc.perform(get("/api/cards")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        int consumables=0;for(var row:rows){if("CONSUMABLE".equals(row.path("type").asText())) {consumables++;assertTrue(row.path("faction").isNull());assertTrue(row.path("rarity").isNull());assertTrue(Set.of("Rimedi della nonna","Imprevisti","Cimeli di famiglia").contains(row.path("category").asText()));}else {assertEquals("ELDER",row.path("type").asText());assertTrue(Set.of("WISE","GRUMBLERS","NOSTALGIC","FORGETFUL").contains(row.path("faction").asText()));}}
        assertEquals(15,consumables);
        mvc.perform(get("/api/packs")).andExpect(status().isOk()).andExpect(jsonPath("$[?(@.code == 'MEMORIES')].price",contains(100)));
    }
    @Test void publicPublicationAndMaintenanceShapesRemainCompatible() throws Exception {
        mvc.perform(get("/api/public/publications")).andExpect(status().isOk()).andExpect(jsonPath("$[0]",aMapWithSize(6))).andExpect(jsonPath("$[0].kind").value("faq")).andExpect(jsonPath("$[0].order").value(1));
        mvc.perform(get("/api/public/maintenance")).andExpect(status().isOk()).andExpect(jsonPath("$.active").isBoolean()).andExpect(jsonPath("$.scheduled").isBoolean());
    }
    @Test void cookieConsentRequiresLiteralBooleansAndHistoryUsesIsoDates() throws Exception {
        var s=session(player());
        mvc.perform(get("/api/privacy/cookies").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.recorded").value(false));
        problem(mvc.perform(put("/api/privacy/cookies").session(s).with(csrf()).contentType("application/json").content("{\"analytics\":\"true\"}")),400);
        mvc.perform(get("/api/privacy/cookies").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.recorded").value(false));
        mvc.perform(put("/api/privacy/cookies").session(s).with(csrf()).contentType("application/json").content("{\"analytics\":true,\"marketing\":false}")).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(4))).andExpect(jsonPath("$.analytics").value(true)).andExpect(jsonPath("$.necessary").value(true));
        var response=mvc.perform(get("/api/privacy/consents").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$",hasSize(1))).andExpect(jsonPath("$[0].action").value("SALVATO")).andReturn();
        assertDoesNotThrow(()->Instant.parse(json.readTree(response.getResponse().getContentAsString()).get(0).get("date").asText()));
    }
    private static final String TICKET="{\"type\":\"SUPPORT\",\"subject\":\"Test subject\",\"message\":\"A synthetic message\"}";
    @Test void supportReceiptsAndListsUseStableOwnerScopedFields() throws Exception {
        var u=player();var s=session(u);
        var created=mvc.perform(post("/api/support/messages").session(s).with(csrf()).contentType("application/json").content(TICKET)).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(3))).andExpect(jsonPath("$.status").value("OPENED")).andReturn();
        long id=json.readTree(created.getResponse().getContentAsString()).get("ticketId").asLong();
        mvc.perform(get("/api/support/messages").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$[0]",aMapWithSize(6))).andExpect(jsonPath("$[0].id").value((int)id)).andExpect(jsonPath("$[0].type").value("SUPPORT"));
        mvc.perform(get("/api/support/messages/"+id+"/replies").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$",hasSize(0)));
        problem(mvc.perform(get("/api/support/messages/"+id+"/replies").session(session(player()))),403);
    }
    @Test void existingSupportRateLimitReturnsProblemDetail() throws Exception {
        var s=session(player());for(int i=0;i<5;i++)mvc.perform(post("/api/support/messages").session(s).with(csrf()).contentType("application/json").content(TICKET)).andExpect(status().isOk());
        problem(mvc.perform(post("/api/support/messages").session(s).with(csrf()).contentType("application/json").content(TICKET)),429);
    }
    @Test void historyAndDashboardDoNotSerializeJpaTradeEntities() throws Exception {
        var a=player();var b=player();var outsider=player();var m=completed(a,b);var t=trades.saveAndFlush(new Trade(a.getId(),b.getId(),Instant.now().plusSeconds(3600)));
        trades.saveAndFlush(new Trade(outsider.getId(),b.getId(),Instant.now().plusSeconds(3600)));
        var s=session(a);
        mvc.perform(get("/api/battles/history").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$",hasSize(1))).andExpect(jsonPath("$[0].id").value(m.getId().intValue())).andExpect(jsonPath("$[0].outcome").value("PAREGGIO"));
        mvc.perform(get("/api/matches/"+m.getId()).session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.historyJson").isString()).andExpect(jsonPath("$.replay.turns[0].rounds[0].playerCard").value("A")).andExpect(jsonPath("$.isChallenger").value(true)).andExpect(jsonPath("$.winnerId").value(nullValue()));
        mvc.perform(get("/api/dashboard").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.trades",hasSize(1))).andExpect(jsonPath("$.trades[0]",aMapWithSize(8))).andExpect(jsonPath("$.trades[0].id").value(t.getId().intValue())).andExpect(jsonPath("$.trades[0].offeredCardId").doesNotExist());
        problem(mvc.perform(get("/api/matches/"+m.getId()).session(session(outsider))),403);
    }
    @Test void runningProgressOmitsFinalResultAndFutureTurns() throws Exception {
        var a=player();var b=player();var c=pending(a,b);
        battles.saveAndFlush(new ActiveBattle(c.getId(),Instant.now().plusSeconds(15),1,42L,20,20,"DECK_EXHAUSTED",null,LOG));
        mvc.perform(get("/api/challenges/"+c.getId()+"/progress").session(session(a))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS")).andExpect(jsonPath("$.turns",hasSize(0))).andExpect(jsonPath("$.visibleTurns").value(0)).andExpect(jsonPath("$.isChallenger").value(true)).andExpect(jsonPath("$.outcome").doesNotExist()).andExpect(jsonPath("$.winnerId").doesNotExist()).andExpect(jsonPath("$.reason").doesNotExist());
    }
    @Test void completedProgressExposesTypedTurnsAndNullableWinner() throws Exception {
        var a=player();var b=player();var c=completed(a,b);
        battles.saveAndFlush(new ActiveBattle(c.getId(),Instant.now().minusSeconds(10),1,42L,20,20,"DECK_EXHAUSTED",null,LOG));
        mvc.perform(get("/api/challenges/"+c.getId()+"/progress").session(session(b))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED")).andExpect(jsonPath("$.outcome").value("PAREGGIO")).andExpect(jsonPath("$.winnerId").value(nullValue())).andExpect(jsonPath("$.turns[0].rounds[0].playerCard").value("A")).andExpect(jsonPath("$.turns[0].playerHousePoints").value(20)).andExpect(jsonPath("$.isChallenger").value(false));
    }
    @Test void localizedErrorsAndEmpty204RetainCorrectStatuses() throws Exception {
        var a=player();var b=player();var s=session(a);var c=pending(a,b);
        problem(mvc.perform(get("/api/cards/not-an-id")),400);problem(mvc.perform(get("/api/credits")),401);
        problem(mvc.perform(post("/api/auth/logout").session(s)),403);
        problem(mvc.perform(get("/api/matches/9223372036854775807").session(s)),404);
        problem(mvc.perform(get("/api/challenges/"+c.getId()+"/progress").session(s)),409);
        problem(mvc.perform(post("/api/challenges").session(s).with(csrf()).contentType("application/json").content("{\"recipientId\":1.5,\"deckId\":1}")),400);
        mvc.perform(post("/api/auth/logout").session(s).with(csrf())).andExpect(status().isNoContent()).andExpect(content().string(""));
    }
    @Test void maintenanceValidatesPayloadAndReturns503Problem() throws Exception {
        var manager=player();manager.setRoleId(roles.findByNameIgnoreCase("ADMIN").orElseThrow().getId());users.saveAndFlush(manager);
        var s=session(manager);String end=Instant.now().plusSeconds(3600).toString();
        problem(mvc.perform(put("/api/backoffice/maintenance").session(s).with(csrf()).contentType("application/json").content("{\"endsAt\":\""+end+"\",\"message\":\"Test\",\"unknown\":true}")),400);
        mvc.perform(put("/api/backoffice/maintenance").session(s).with(csrf()).contentType("application/json").content("{\"endsAt\":\""+end+"\",\"message\":\"Manutenzione di prova\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true)).andExpect(jsonPath("$.endsAt").isString());
        problem(mvc.perform(post("/api/packs/"+packs.findByName("MEMORIES").orElseThrow().getId()+"/buy").session(session(player())).with(csrf())),503);
        mvc.perform(delete("/api/backoffice/maintenance").session(s).with(csrf())).andExpect(status().isNoContent()).andExpect(content().string(""));
    }
    @Test void generatedOpenApiContainsTypedContractsAndProblemResponses() throws Exception {
        var result=mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath("$.info.version").value("8.4.0")).andReturn();
        var spec=json.readTree(result.getResponse().getContentAsString());var schemas=spec.path("components").path("schemas");
        for(String name:List.of("ProfileStats","CreditsResponse","StreakResponse","DashboardResponse","MatchResponse","CookieResponse","ConsentResponse","SupportReceipt","SupportItem","SupportReply","MaintenanceResponse","GameModeResponse","PublicationResponse","DeckValidationResponse","BattleTurn","ApiProblem"))assertTrue(schemas.has(name),name);
        assertTrue(schemas.path("CardData").path("properties").path("type").path("enum").isArray());
        assertFalse(schemas.path("PackData").path("properties").path("code").has("enum"));
        var paths=spec.path("paths");
        assertTrue(paths.path("/api/support/messages").path("post").path("responses").path("429").path("content").has("application/problem+json"));
        assertTrue(paths.path("/api/trades/{id}/accept").path("post").path("responses").path("409").path("content").has("application/problem+json"));
        assertTrue(paths.path("/api/packs/{id}/buy").path("post").path("responses").path("503").path("content").has("application/problem+json"));
        assertFalse(paths.path("/api/auth/logout").path("post").path("responses").path("204").has("content"));
    }
}
