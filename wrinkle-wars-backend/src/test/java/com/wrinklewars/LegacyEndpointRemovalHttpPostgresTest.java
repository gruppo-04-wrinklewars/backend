package com.wrinklewars;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.AuthService;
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
import org.springframework.web.method.HandlerMethod;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Verifies removal of only the seven retired routes and continued canonical contracts. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class LegacyEndpointRemovalHttpPostgresTest {
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired UserAccountRepository users;
    @Autowired CardPackRepository packs;
    @Autowired PackPurchaseRepository purchases;
    @Autowired ObjectMapper json;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(){String k="be92_"+UUID.randomUUID().toString().replace("-","");return auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private JsonNode tree(ResultActions r)throws Exception{return json.readTree(r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    private void absent(ResultActions r)throws Exception{var result=r.andExpect(status().isNotFound()).andReturn();assertFalse(result.getHandler() instanceof HandlerMethod,"Retired URL must not resolve to an API controller");}
    @Test void retiredReadsAreAbsentAndCanonicalReadsKeepTheirContracts()throws Exception{
        var s=session(player());
        for(String path:List.of("/api/shop/packs","/api/shop/collection","/api/my-decks","/api/matches"))absent(mvc.perform(get(path).session(s)));
        assertFalse(tree(mvc.perform(get("/api/packs"))).isEmpty());
        for(String path:List.of("/api/collection","/api/decks","/api/battles/history")){
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            assertTrue(tree(mvc.perform(get(path).session(s))).isArray(),path);
        }
        assertEquals(0,tree(mvc.perform(get("/api/battles/history").session(s).param("page","0").param("limit","1"))).size());
    }
    @Test void removedPurchaseDoesNotChargeOrCreatePackAndCanonicalUsesModelId()throws Exception{
        var u=player();u.setCreditBalance(100);users.saveAndFlush(u);var s=session(u);var p=packs.findByName("MEMORIES").orElseThrow();int count=purchases.findByUserIdOrderByPurchasedAtDesc(u.getId()).size();
        absent(mvc.perform(post("/api/shop/purchase").session(s).with(csrf()).contentType("application/json").content("{\"pack\":\"MEMORIES\"}")));
        assertEquals(count,purchases.findByUserIdOrderByPurchasedAtDesc(u.getId()).size());assertEquals(100,users.findById(u.getId()).orElseThrow().getCreditBalance());
        var bought=tree(mvc.perform(post("/api/packs/"+p.getId()+"/buy").session(s).with(csrf())));assertEquals(p.getId().intValue(),bought.path("packId").asInt());assertEquals(0,bought.path("credits").asInt());assertEquals(count+1,purchases.findByUserIdOrderByPurchasedAtDesc(u.getId()).size());
        assertEquals(0,users.findById(u.getId()).orElseThrow().getCreditBalance());
    }
    @Test void removedSocialRoutesDoNotResolveToControllers()throws Exception{
        var s=session(player());
        for(String kind:List.of("trades","challenges"))absent(mvc.perform(post("/api/"+kind+"/1/decline").session(s).with(csrf())));
        // Existing maintenance and direct-trade tests use real proposals and verify canonical rejection.
        mvc.perform(get("/api/matches/9223372036854775807").session(s)).andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Partita non trovata"));
    }
    @Test void openApiOmitsRetiredRoutesAndPreservesCanonicalOperations()throws Exception{
        var spec=tree(mvc.perform(get("/v3/api-docs")));var paths=spec.path("paths");
        for(String path:List.of("/api/shop/purchase","/api/shop/packs","/api/shop/collection","/api/my-decks","/api/matches","/api/trades/{id}/decline","/api/challenges/{id}/decline"))assertFalse(paths.has(path),path);
        for(String path:List.of("/api/packs","/api/collection","/api/decks","/api/battles/history","/api/matches/{id}","/api/challenges/{id}/progress"))assertTrue(paths.path(path).has("get"),path);
        for(String path:List.of("/api/packs/{id}/buy","/api/trades/{id}/reject","/api/challenges/{id}/reject"))assertTrue(paths.path(path).has("post"),path);
        assertTrue(paths.path("/api/packs/{id}/buy").path("post").path("responses").path("503").path("content").has("application/problem+json"));
        assertTrue(spec.path("components").path("schemas").path("MatchResponse").path("properties").has("replay"));
    }
}
