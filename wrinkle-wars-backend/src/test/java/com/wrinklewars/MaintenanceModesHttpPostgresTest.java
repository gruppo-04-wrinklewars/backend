package com.wrinklewars;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.*;
import jakarta.persistence.EntityManager;
import java.time.Instant;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Verifies maintenance and mode contracts without changing the existing game policy. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class MaintenanceModesHttpPostgresTest {
    private static final String PUBLIC="/api/public/maintenance", STAFF="/api/backoffice/maintenance";
    private static final String MESSAGE="Manutenzione di prova BE-91";
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired GameService game;
    @Autowired SocialService social;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired DeckRepository decks;
    @Autowired CardInstanceRepository cards;
    @Autowired CardCatalogRepository catalog;
    @Autowired CardPackRepository packs;
    @Autowired PackPurchaseRepository purchases;
    @Autowired ObjectMapper json;
    @Autowired EntityManager em;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();assertNull(em.find(MaintenanceWindow.class,1));}
    private UserAccount player(String role){String k="be91b_"+UUID.randomUUID().toString().replace("-","");var u=auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");u.setRoleId(roles.findByNameIgnoreCase(role).orElseThrow().getId());return users.saveAndFlush(u);}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private MockHttpSession staff(String role){return session(player(role));}
    private Deck deck(UserAccount u){return decks.findByUserIdOrderByUpdatedAtDesc(u.getId()).getFirst();}
    private String body(Object data)throws Exception{return json.writeValueAsString(data);}
    private String deckBody(UserAccount u,String mode)throws Exception{return body(Map.of("name","Synthetic deck","cardIds",game.ids(deck(u).getId()),"mode",mode));}
    private String challengeBody(UserAccount a,UserAccount b,String mode)throws Exception{return body(Map.of("recipientId",b.getId(),"deckId",deck(a).getId(),"mode",mode));}
    private CardInstance spare(UserAccount u){var owned=cards.findByUserId(u.getId()).stream().map(CardInstance::getCardId).collect(java.util.stream.Collectors.toSet());int model=catalog.findAll().stream().map(CardCatalog::getId).filter(id->!owned.contains(id)).min(Integer::compareTo).orElseThrow();return cards.saveAndFlush(new CardInstance(u.getId(),model));}
    private long trade(UserAccount a,UserAccount b,CardInstance first,CardInstance second){return social.sendTrade(a.getId(),b.getId(),first.getId(),second.getCardId()).id();}
    private ResultActions schedule(MockHttpSession s,Instant start,Instant end)throws Exception{var data=new LinkedHashMap<String,Object>();if(start!=null)data.put("startsAt",start.toString());data.put("endsAt",end.toString());data.put("message",MESSAGE);return mvc.perform(put(STAFF).session(s).with(csrf()).contentType("application/json").content(body(data)));}
    private void activate()throws Exception{schedule(staff("ADMIN"),Instant.now().minusSeconds(60),Instant.now().plusSeconds(3600)).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true)).andExpect(jsonPath("$.scheduled").value(false));}
    private JsonNode tree(ResultActions result)throws Exception{return json.readTree(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    private ResultActions problem(ResultActions r,int code)throws Exception{return r.andExpect(status().is(code)).andExpect(content().contentTypeCompatibleWith("application/problem+json")).andExpect(jsonPath("$.status").value(code));}
    private void blocked(ResultActions r)throws Exception{problem(r,503).andExpect(jsonPath("$.detail").value(MESSAGE));}
    private void absent()throws Exception{var p=tree(mvc.perform(get(PUBLIC)));assertEquals(2,p.size());assertFalse(p.path("active").asBoolean());assertFalse(p.path("scheduled").asBoolean());assertFalse(p.has("startsAt"));assertFalse(p.has("endsAt"));assertFalse(p.has("message"));}
    @Test void noWindowKeepsExistingTwoFieldPublicShape()throws Exception{absent();}
    @Test void futureWindowIsScheduledAndDoesNotBlockValidWrites()throws Exception{
        var u=player("USER");var s=session(u);Instant start=Instant.now().truncatedTo(ChronoUnit.SECONDS).plusSeconds(3600),end=start.plusSeconds(600);
        var result=tree(schedule(staff("OWNER"),start,end));assertEquals(5,result.size());assertFalse(result.path("active").asBoolean());assertTrue(result.path("scheduled").asBoolean());assertEquals(start,Instant.parse(result.path("startsAt").asText()));assertEquals(end,Instant.parse(result.path("endsAt").asText()));assertEquals(MESSAGE,result.path("message").asText());assertEquals(result,tree(mvc.perform(get(PUBLIC))));
        mvc.perform(post("/api/decks").session(s).with(csrf()).contentType("application/json").content(deckBody(u,"BASE"))).andExpect(status().isCreated());
    }
    @Test void expiredWindowRetainsMetadataAndAllowsWrites()throws Exception{
        var u=player("USER");Instant end=Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(60),start=end.minusSeconds(600);em.persist(new MaintenanceWindow(start,end,MESSAGE));em.flush();
        var p=tree(mvc.perform(get(PUBLIC)));assertEquals(5,p.size());assertFalse(p.path("active").asBoolean());assertFalse(p.path("scheduled").asBoolean());assertEquals(start,Instant.parse(p.path("startsAt").asText()));assertEquals(end,Instant.parse(p.path("endsAt").asText()));assertEquals(MESSAGE,p.path("message").asText());
        mvc.perform(patch("/api/decks/"+deck(u).getId()).session(session(u)).with(csrf()).contentType("application/json").content(body(Map.of("name","After maintenance")))).andExpect(status().isOk());
    }
    @Test void ownersAndAdminsCanScheduleReplaceAndCancelEvenDuringMaintenance()throws Exception{
        var owner=staff("OWNER");var admin=staff("ADMIN");var end=Instant.now().plusSeconds(3600);
        schedule(owner,null,end).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        schedule(admin,null,end.plusSeconds(60)).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        mvc.perform(delete(STAFF).session(owner).with(csrf())).andExpect(status().isNoContent()).andExpect(content().string(""));em.flush();em.clear();absent();
        schedule(owner,null,end).andExpect(status().isOk());mvc.perform(delete(STAFF).session(admin).with(csrf())).andExpect(status().isNoContent());absent();
        mvc.perform(delete(STAFF).session(admin).with(csrf())).andExpect(status().isNoContent());
    }
    @Test void maintenanceAdministrationRequiresRoleAndCsrf()throws Exception{
        String payload=body(Map.of("endsAt",Instant.now().plusSeconds(3600).toString(),"message",MESSAGE));
        mvc.perform(put(STAFF).with(csrf()).contentType("application/json").content(payload)).andExpect(status().isUnauthorized());
        mvc.perform(delete(STAFF).with(csrf())).andExpect(status().isUnauthorized());
        for(String role:List.of("USER","DEVELOPER")){var s=staff(role);mvc.perform(put(STAFF).session(s).with(csrf()).contentType("application/json").content(payload)).andExpect(status().isForbidden());mvc.perform(delete(STAFF).session(s).with(csrf())).andExpect(status().isForbidden());}
        var owner=staff("OWNER");mvc.perform(put(STAFF).session(owner).contentType("application/json").content(payload)).andExpect(status().isForbidden());mvc.perform(delete(STAFF).session(owner)).andExpect(status().isForbidden());absent();
    }
    @Test void invalidScheduleDoesNotCreateWindow()throws Exception{
        var owner=staff("OWNER");String future=Instant.now().plusSeconds(3600).toString();
        for(var data:List.of(Map.of("message",MESSAGE),Map.of("endsAt","not-a-date","message",MESSAGE),Map.of("startsAt",future,"endsAt",future,"message",MESSAGE),Map.of("endsAt",Instant.now().minusSeconds(60).toString(),"message",MESSAGE),Map.of("endsAt",future,"message"," "),Map.of("endsAt",future,"message","x".repeat(501)),Map.of("endsAt",future,"message",MESSAGE,"extra","no")))
            problem(mvc.perform(put(STAFF).session(owner).with(csrf()).contentType("application/json").content(body(data))),400);
        absent();
    }
    @Test void activeMaintenanceBlocksDeckMutationsButNotValidationOrReads()throws Exception{
        var u=player("USER");var s=session(u);long id=deck(u).getId();String path="/api/decks/"+id,payload=deckBody(u,"BASE");var before=tree(mvc.perform(get(path).session(s)));activate();
        blocked(mvc.perform(post("/api/decks").session(s).with(csrf()).contentType("application/json").content(payload)));
        blocked(mvc.perform(put(path).session(s).with(csrf()).contentType("application/json").content(payload)));
        blocked(mvc.perform(patch(path).session(s).with(csrf()).contentType("application/json").content(body(Map.of("name","Blocked")))));
        blocked(mvc.perform(delete(path).session(s).with(csrf())));
        mvc.perform(post("/api/decks/validate").session(s).with(csrf()).contentType("application/json").content(payload)).andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(true));
        assertEquals(before,tree(mvc.perform(get(path).session(s))));assertEquals(1,decks.countByUserId(u.getId()));
        for(String p:List.of("/api/cards","/api/packs","/api/rules","/api/game-modes","/api/public/publications",PUBLIC))mvc.perform(get(p)).andExpect(status().isOk());
    }
    @Test void activeMaintenanceBlocksCanonicalPurchaseAndPackOpening()throws Exception{
        var u=player("USER");u.setCreditBalance(100);users.saveAndFlush(u);var s=session(u);var pack=packs.findByName("MEMORIES").orElseThrow();long id=purchases.findByUserIdOrderByPurchasedAtDesc(u.getId()).getFirst().getId();var before=tree(mvc.perform(get("/api/inventory/packs").session(s)));activate();
        blocked(mvc.perform(post("/api/packs/"+pack.getId()+"/buy").session(s).with(csrf())));
        blocked(mvc.perform(post("/api/inventory/packs/"+id+"/open").session(s).with(csrf())));
        assertEquals(before,tree(mvc.perform(get("/api/inventory/packs").session(s))));assertEquals("UNOPENED",purchases.findById(id).orElseThrow().getStatus());assertEquals(100,users.findById(u.getId()).orElseThrow().getCreditBalance());
        mvc.perform(get("/api/collection").session(s)).andExpect(status().isOk());
    }
    @Test void activeMaintenanceBlocksSocialCreationAndAcceptanceWithoutTransferringCards()throws Exception{
        var a=player("USER");var b=player("USER");var sa=session(a);var sb=session(b);var first=spare(a);var second=spare(b);long challenge=social.sendChallenge(a.getId(),b.getId(),deck(a).getId()).id();long trade=trade(a,b,first,second);activate();
        blocked(mvc.perform(post("/api/challenges").session(sa).with(csrf()).contentType("application/json").content(challengeBody(a,b,"BASE"))));
        blocked(mvc.perform(post("/api/challenges/automatic").session(sa).with(csrf()).contentType("application/json").content(body(Map.of("deckId",deck(a).getId(),"mode","BASE")))));
        blocked(mvc.perform(post("/api/challenges/"+challenge+"/accept").session(sb).with(csrf()).contentType("application/json").content(body(Map.of("deckId",deck(b).getId())))));
        blocked(mvc.perform(post("/api/trades").session(sa).with(csrf()).contentType("application/json").content(body(Map.of("recipientId",b.getId(),"offeredCardId",first.getId(),"requestedCardId",second.getCardId())))));
        blocked(mvc.perform(post("/api/trades/"+trade+"/accept").session(sb).with(csrf())));
        mvc.perform(get("/api/challenges/"+challenge).session(sb)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));mvc.perform(get("/api/trades/"+trade).session(sb)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
        assertEquals(a.getId(),cards.findById(first.getId()).orElseThrow().getUserId());assertEquals(b.getId(),cards.findById(second.getId()).orElseThrow().getUserId());
    }
    @Test void activeMaintenanceAllowsParticipantRejectionAndCancellation()throws Exception{
        var a=player("USER");var b=player("USER");var c=player("USER");var d=player("USER");var first=spare(a);var second=spare(b);var third=spare(c);var fourth=spare(d);
        long ch1=social.sendChallenge(a.getId(),b.getId(),deck(a).getId()).id(),ch2=social.sendChallenge(c.getId(),d.getId(),deck(c).getId()).id();long tr1=trade(a,b,first,second),tr2=trade(c,d,third,fourth);activate();
        mvc.perform(post("/api/challenges/"+ch1+"/decline").session(session(b)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/api/trades/"+tr1+"/decline").session(session(b)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/api/challenges/"+ch1+"/reject").session(session(b)).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DECLINED"));
        mvc.perform(post("/api/challenges/"+ch2+"/cancel").session(session(c)).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(post("/api/trades/"+tr1+"/reject").session(session(b)).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DECLINED"));
        mvc.perform(post("/api/trades/"+tr2+"/cancel").session(session(c)).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        assertEquals("AVAILABLE",cards.findById(first.getId()).orElseThrow().getStatus());assertEquals("AVAILABLE",cards.findById(third.getId()).orElseThrow().getStatus());
        mvc.perform(post("/api/trades/"+tr1+"/reject").session(session(c)).with(csrf())).andExpect(status().isForbidden());
    }
    @Test void modesStayPublicAndAilmentsIsRejectedForDecksAndChallenges()throws Exception{
        var list=tree(mvc.perform(get("/api/game-modes")));assertEquals(2,list.size());assertEquals(json.valueToTree(Map.of("code","BASE","name","Rissa","enabled",true)),list.get(0));assertEquals(json.valueToTree(Map.of("code","AILMENTS","name","Acciacchi","enabled",false)),list.get(1));
        var a=player("USER");var b=player("USER");var sa=session(a);String disabled=deckBody(a,"AILMENTS");long id=deck(a).getId();
        problem(mvc.perform(post("/api/decks/validate").session(sa).with(csrf()).contentType("application/json").content(disabled)),409).andExpect(jsonPath("$.detail").value("Acciacchi in arrivo"));
        problem(mvc.perform(post("/api/decks").session(sa).with(csrf()).contentType("application/json").content(disabled)),409).andExpect(jsonPath("$.detail").value("Acciacchi in arrivo"));
        problem(mvc.perform(put("/api/decks/"+id).session(sa).with(csrf()).contentType("application/json").content(disabled)),409).andExpect(jsonPath("$.detail").value("Acciacchi in arrivo"));
        problem(mvc.perform(post("/api/challenges").session(sa).with(csrf()).contentType("application/json").content(challengeBody(a,b,"AILMENTS"))),409).andExpect(jsonPath("$.detail").value("Acciacchi in arrivo"));
        problem(mvc.perform(post("/api/challenges/automatic").session(sa).with(csrf()).contentType("application/json").content(body(Map.of("deckId",id,"mode","AILMENTS")))),409).andExpect(jsonPath("$.detail").value("Acciacchi in arrivo"));
    }
    /** Accepts the scalar or OpenAPI 3.1 union representation, rejecting missing or unexpected types. */
    private static void assertSchemaType(JsonNode property,String expected,boolean allowNull){
        JsonNode type=property.path("type");
        assertFalse(property.isMissingNode(),"Missing schema property");
        if(type.isTextual()){
            assertEquals(expected,type.asText(),"Unexpected schema: "+property);
            return;
        }
        assertTrue(type.isArray(),"Missing or invalid schema type: "+property);
        Set<String> types=new HashSet<>();
        for(JsonNode item:type){
            assertTrue(item.isTextual(),"Non-string schema type: "+property);
            assertTrue(types.add(item.asText()),"Duplicate schema type: "+property);
        }
        assertTrue(types.equals(Set.of(expected)) || (allowNull && types.equals(Set.of(expected,"null"))),
            "Unexpected schema types: "+property);
    }
    @Test void swaggerPreservesMaintenanceAndModeContractsAndProblemResponses()throws Exception{
        var spec=tree(mvc.perform(get("/v3/api-docs")));
        var schemas=spec.path("components").path("schemas");
        var m=schemas.path("MaintenanceResponse").path("properties");
        for(String name:List.of("active","scheduled"))assertSchemaType(m.path(name),"boolean",false);
        for(String name:List.of("startsAt","endsAt")){
            assertSchemaType(m.path(name),"string",true);
            assertEquals("date-time",m.path(name).path("format").asText(),"Unexpected timestamp schema: "+m.path(name));
        }
        assertSchemaType(m.path("message"),"string",true);
        var mode=schemas.path("GameModeResponse").path("properties");
        assertTrue(mode.has("code"));
        assertSchemaType(mode.path("enabled"),"boolean",false);
        assertSchemaType(mode.path("name"),"string",false);
        var paths=spec.path("paths");for(String path:List.of("/api/challenges","/api/challenges/automatic","/api/challenges/{id}/accept","/api/trades","/api/trades/{id}/accept","/api/packs/{id}/buy","/api/inventory/packs/{id}/open","/api/decks"))assertTrue(paths.path(path).path("post").path("responses").path("503").path("content").has("application/problem+json"),path);
        for(String verb:List.of("put","patch","delete"))assertTrue(paths.path("/api/decks/{id}").path(verb).path("responses").path("503").path("content").has("application/problem+json"),verb);
        for(String path:List.of("/api/decks/validate","/api/challenges","/api/challenges/automatic"))assertTrue(paths.path(path).path("post").path("responses").path("409").path("content").has("application/problem+json"),path);
        assertFalse(paths.path(STAFF).path("delete").path("responses").path("204").has("content"));
    }
}
