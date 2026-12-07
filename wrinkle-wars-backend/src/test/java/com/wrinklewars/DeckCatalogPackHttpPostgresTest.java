package com.wrinklewars;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.*;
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
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Verifies deck, catalog and pack HTTP contracts using disposable PostgreSQL. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class DeckCatalogPackHttpPostgresTest {
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired GameService game;
    @Autowired BackofficeManagementService management;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired DeckRepository decks;
    @Autowired ElderCardRepository elders;
    @Autowired ConsumableCardRepository consumables;
    @Autowired CardInstanceRepository instances;
    @Autowired CardPackRepository packs;
    @Autowired PackPurchaseRepository purchases;
    @Autowired RarityCatalogRepository rarities;
    @Autowired ObjectMapper json;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(){String k="be89_"+UUID.randomUUID().toString().replace("-","");return auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private Deck starter(UserAccount u){return decks.findByUserIdOrderByUpdatedAtDesc(u.getId()).getFirst();}
    private String body(String name,List<Long> ids,String mode) throws Exception {var m=new LinkedHashMap<String,Object>();m.put("name",name);m.put("cardIds",ids);if(mode!=null)m.put("mode",mode);return json.writeValueAsString(m);}
    private JsonNode tree(ResultActions r) throws Exception {return json.readTree(r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    private JsonNode find(JsonNode rows,String key,String value){for(var row:rows)if(value.equals(row.path(key).asText()))return row;throw new AssertionError("Missing "+key+"="+value);}
    private boolean errorContains(UserAccount u,List<Long> ids,String part){return ((List<?>)game.validate(u.getId(),ids).get("errors")).stream().anyMatch(x->x.toString().contains(part));}
    private ResultActions problem(ResultActions r,int code) throws Exception {return r.andExpect(status().is(code)).andExpect(content().contentTypeCompatibleWith("application/problem+json")).andExpect(jsonPath("$.status").value(code)).andExpect(jsonPath("$.type").value("about:blank"));}
    @Test void rulesReflectActualRarityLimitsAndExistingConstants() throws Exception {
        var r=tree(mvc.perform(get("/api/rules")));
        assertEquals(15,r.path("minDeckSize").asInt());assertEquals(20,r.path("maxDeckSize").asInt());assertEquals(90,r.path("baseWeight").asInt());assertEquals(5,r.path("weightPerCard").asInt());
        assertEquals(1,r.path("maxFactionNumerator").asInt());assertEquals(2,r.path("maxFactionDenominator").asInt());assertEquals(20,r.path("housePoints").asInt());assertEquals(40,r.path("maxTurns").asInt());
        assertEquals(10,r.path("maxDecks").asInt());assertEquals(100,r.path("maxDeckNameLength").asInt());assertEquals(3,r.path("maxRewardedMatches").asInt());
        var limits=r.path("rarityLimits");var copies=r.path("copyLimits");assertEquals(4,limits.size());assertEquals(4,copies.size());assertTrue(limits.has("PORCELAIN"));assertTrue(limits.get("PORCELAIN").isNull());
        for(var e:Map.of("SILVER",8,"GOLD",4,"DIAMOND",2).entrySet())assertEquals(e.getValue().intValue(),limits.path(e.getKey()).asInt());
        for(var e:Map.of("PORCELAIN",4,"SILVER",3,"GOLD",2,"DIAMOND",1).entrySet())assertEquals(e.getValue().intValue(),copies.path(e.getKey()).asInt());
        assertNull(rarities.findByNameIgnoreCase("PORCELAIN").orElseThrow().getMaxCardsPerDeck());
    }
    @Test void validateAndSaveShareModeHandling() throws Exception {
        var u=player();var s=session(u);var d=starter(u);var ids=game.ids(d.getId());
        for(String mode:Arrays.asList(null,"BASE"))mvc.perform(post("/api/decks/validate").session(s).with(csrf()).contentType("application/json").content(body("Synthetic",ids,mode))).andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(true)).andExpect(jsonPath("$.count").value(15));
        var disabled=body("Synthetic",ids,"AILMENTS");
        problem(mvc.perform(post("/api/decks/validate").session(s).with(csrf()).contentType("application/json").content(disabled)),409).andExpect(jsonPath("$.detail").value("Acciacchi in arrivo"));
        problem(mvc.perform(post("/api/decks").session(s).with(csrf()).contentType("application/json").content(disabled)),409);
        problem(mvc.perform(put("/api/decks/"+d.getId()).session(s).with(csrf()).contentType("application/json").content(disabled)),409);
    }
    @Test void fractionalAndOutOfRangeModelIdsAreNotCoerced() throws Exception {
        var u=player();var s=session(u);long id=game.ids(starter(u).getId()).getFirst();
        problem(mvc.perform(post("/api/decks/validate").session(s).with(csrf()).contentType("application/json").content("{\"cardIds\":["+id+".5]}")),400);
        problem(mvc.perform(post("/api/decks/validate").session(s).with(csrf()).contentType("application/json").content("{\"cardIds\":[9223372036854775808]}")),400);
        var invalid=tree(mvc.perform(post("/api/decks/validate").session(s).with(csrf()).contentType("application/json").content("{\"cardIds\":["+(id+4294967296L)+",null,-1]}")));
        assertFalse(invalid.path("valid").asBoolean());assertEquals(0,invalid.path("weight").asInt());assertEquals(3,invalid.path("count").asInt());
        mvc.perform(post("/api/decks/validate").session(s).with(csrf()).contentType("application/json").content("{\"cardIds\":[\""+id+"\"]}")).andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
    }
    @Test void deckSummaryUsesModelIdsAndRetainsRepeatedCopies() throws Exception {
        var u=player();var s=session(u);var ids=game.ids(starter(u).getId());
        List<Long> candidate=null;long repeated=0;
        outer: for(long id:ids){
            var extra=instances.saveAndFlush(new CardInstance(u.getId(),(int)id));
            for(int j=0;j<ids.size();j++)if(!ids.get(j).equals(id)){
                var attempt=new ArrayList<>(ids);attempt.set(j,id);
                if(Boolean.TRUE.equals(game.validate(u.getId(),attempt).get("valid"))){candidate=attempt;repeated=id;break outer;}
            }
            instances.delete(extra);instances.flush();
        }
        assertNotNull(candidate,"A valid repeated-card starter variant must exist");
        var result=mvc.perform(post("/api/decks").session(s).with(csrf()).contentType("application/json").content(body("Repeated models",candidate,null))).andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber()).andExpect(jsonPath("$.mode").value("BASE")).andReturn();
        var created=json.readTree(result.getResponse().getContentAsString());long id=created.path("id").asLong();assertEquals(2,Collections.frequency(game.ids(id),repeated));
        var detail=tree(mvc.perform(get("/api/decks/"+id).session(s)));assertEquals(created.path("cardIds").size(),detail.path("cardIds").size());assertEquals(id,detail.path("id").asLong());
        problem(mvc.perform(get("/api/decks/"+id).session(session(player()))),404);
    }
    @Test void deckNameAndCountLimitsRemainEnforced() throws Exception {
        var u=player();var s=session(u);var d=starter(u);var ids=game.ids(d.getId());
        // Rejected save methods roll back the surrounding transaction; verify accepted writes first.
        mvc.perform(patch("/api/decks/"+d.getId()).session(s).with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("name","x".repeat(100))))).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("x".repeat(100)));
        for(int i=1;i<=9;i++)mvc.perform(post("/api/decks").session(s).with(csrf()).contentType("application/json").content(body("Deck "+i,ids,null))).andExpect(status().isCreated());
        assertEquals(10,decks.countByUserId(u.getId()));
        problem(mvc.perform(post("/api/decks").session(s).with(csrf()).contentType("application/json").content(body("x".repeat(101),ids,null))),400);
        problem(mvc.perform(post("/api/decks").session(s).with(csrf()).contentType("application/json").content(body("Eleventh",ids,null))),409);
    }
    @Test void sizeWeightAndFactionBoundariesRemainUnchanged() {
        var u=player();var ids=game.ids(starter(u).getId());
        var validation=game.validate(u.getId(),ids);assertEquals(true,validation.get("valid"));assertEquals(165,validation.get("maxWeight"));assertEquals(7,validation.get("maxFaction"));
        assertTrue(errorContains(u,ids.subList(0,14),"15"));assertTrue(errorContains(u,Collections.nCopies(21,ids.getFirst()),"15"));
        var twenty=game.validate(u.getId(),Collections.nCopies(20,ids.getFirst()));assertEquals(190,twenty.get("maxWeight"));assertEquals(10,twenty.get("maxFaction"));assertFalse(((List<?>)twenty.get("errors")).stream().anyMatch(x->x.toString().contains("15–20")));
        var heavy=elders.findAll().stream().max(Comparator.comparingInt(x->x.getAtk()+x.getHp())).orElseThrow();assertTrue(errorContains(u,Collections.nCopies(20,heavy.getCardId().longValue()),"Peso "));
        var grouped=elders.findAll().stream().filter(ElderCard::isActive).collect(java.util.stream.Collectors.groupingBy(ElderCard::getFactionId));
        var samples=grouped.values().stream().map(x->x.getFirst().getCardId().longValue()).toList();
        var seven=new ArrayList<Long>();seven.addAll(Collections.nCopies(7,samples.get(0)));seven.addAll(Collections.nCopies(4,samples.get(1)));seven.addAll(Collections.nCopies(4,samples.get(2)));
        assertFalse(errorContains(u,seven,"fazione supera"));seven.set(7,samples.get(0));assertTrue(errorContains(u,seven,"fazione supera"));
    }
    @Test void rarityAndCopyCapsRemainIndependent() {
        var u=player();
        for(var entry:Map.of("PORCELAIN",4,"SILVER",3,"GOLD",2,"DIAMOND",1).entrySet()){
            var r=rarities.findByNameIgnoreCase(entry.getKey()).orElseThrow();var model=elders.findAll().stream().filter(c->c.isActive()&&c.getRarityId().equals(r.getId())).findFirst().orElseThrow();
            assertFalse(errorContains(u,Collections.nCopies(entry.getValue(),model.getCardId().longValue()),"Superato limite copie"));
            assertTrue(errorContains(u,Collections.nCopies(entry.getValue()+1,model.getCardId().longValue()),"Superato limite copie"));
            int total=r.getMaxCardsPerDeck()==null?20:r.getMaxCardsPerDeck()+1;
            assertEquals(r.getMaxCardsPerDeck()!=null,errorContains(u,Collections.nCopies(total,model.getCardId().longValue()),"Troppe carte della stessa rarità"));
            if(r.getMaxCardsPerDeck()!=null)assertFalse(errorContains(u,Collections.nCopies(r.getMaxCardsPerDeck().intValue(),model.getCardId().longValue()),"Troppe carte della stessa rarità"));
        }
    }
    @Test void retiredOwnedModelsRemainReadableButAreNotDeckEligible() throws Exception {
        var u=player();int id=game.ids(starter(u).getId()).getFirst().intValue();var e=elders.findByCardId(id).orElseThrow();e.setActive(false);elders.saveAndFlush(e);
        mvc.perform(get("/api/cards/"+id)).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.availableForDeck").value(false));
        assertFalse(find(tree(mvc.perform(get("/api/cards"))),"id",String.valueOf(id)).path("active").asBoolean());
        for(var card:tree(mvc.perform(get("/api/cards").param("activeOnly","true")))){assertTrue(card.path("active").asBoolean());assertNotEquals(id,card.path("id").asInt());}
        var owned=find(tree(mvc.perform(get("/api/collection").session(session(u)))),"cardId",String.valueOf(id));assertEquals(1,owned.path("quantity").asInt());assertEquals(0,owned.path("availableQuantityForDeck").asInt());
        assertTrue(errorContains(u,game.ids(starter(u).getId()),"Carta non combattente"));
    }
    @Test void collectionCountsOwnedCopiesSeparatelyFromTradeAvailability() throws Exception {
        var u=player();int id=game.ids(starter(u).getId()).getFirst().intValue();instances.saveAndFlush(new CardInstance(u.getId(),id));
        var locked=new CardInstance(u.getId(),id);locked.setStatus("LOCKED_TRADE");instances.saveAndFlush(locked);
        int consumable=consumables.findAll().getFirst().getCardId();instances.saveAndFlush(new CardInstance(u.getId(),consumable));
        var s=session(u);var collection=tree(mvc.perform(get("/api/collection").session(s)));var model=find(collection,"cardId",String.valueOf(id));
        assertEquals(3,model.path("quantity").asInt());assertEquals(2,model.path("availableQuantityForDeck").asInt());
        var item=find(collection,"cardId",String.valueOf(consumable));assertEquals(1,item.path("quantity").asInt());assertEquals(0,item.path("availableQuantityForDeck").asInt());
        var c=tree(mvc.perform(get("/api/cards/"+consumable)));for(String field:List.of("faction","rarity","atk","hp","weight"))assertTrue(c.path(field).isNull(),field);assertTrue(c.path("category").isTextual());assertTrue(c.path("effect").isTextual());assertFalse(c.path("availableForDeck").asBoolean());
        mvc.perform(get("/api/shop/collection").session(s)).andExpect(status().isNotFound());problem(mvc.perform(get("/api/collection")),401);
    }
    private Map<String,Integer> composition(JsonNode pack){var result=new HashMap<String,Integer>();for(var row:pack.path("content"))assertNull(result.put(row.path("kind").asText(),row.path("count").asInt()));return result;}
    private void pack(JsonNode rows,String code,int price,boolean enabled,Map<String,Integer> expected){var p=find(rows,"code",code);assertEquals(price,p.path("price").asInt());assertEquals(enabled,p.path("enabled").asBoolean());assertEquals(expected,composition(p));var expanded=new HashMap<String,Integer>();p.path("rarities").forEach(x->expanded.merge(x.asText(),1,Integer::sum));assertEquals(expected,expanded);}
    @Test void seededPackCompositionAndPricesStayUnchanged() throws Exception {
        var rows=tree(mvc.perform(get("/api/packs")));
        pack(rows,"MEMORIES",100,true,Map.of("PORCELAIN",4,"SILVER",1));pack(rows,"MEDALS",400,true,Map.of("PORCELAIN",2,"SILVER",2,"GOLD",1));pack(rows,"RELICS",1000,true,Map.of("SILVER",2,"GOLD",2,"DIAMOND",1));pack(rows,"DRAWER",100,false,Map.of("Rimedi della nonna",1,"Imprevisti",1,"Cimeli di famiglia",1));
        mvc.perform(get("/api/shop/packs")).andExpect(status().isNotFound());
    }
    @Test void staffDefinedPackCompositionIsReadFromDatabase() throws Exception {
        var staff=player();staff.setRoleId(roles.findByNameIgnoreCase("DEVELOPER").orElseThrow().getId());users.saveAndFlush(staff);
        int p=rarities.findByNameIgnoreCase("PORCELAIN").orElseThrow().getId(),s=rarities.findByNameIgnoreCase("SILVER").orElseThrow().getId();String code="BE89_"+UUID.randomUUID().toString().replace("-","").toUpperCase(Locale.ROOT);
        management.createPack(staff.getId(),Map.of("name",code,"priceCredits",123,"imageUrl","https://example.org/pack.png","mode","BASE","quantities",Map.of(String.valueOf(p),3,String.valueOf(s),2)));
        pack(tree(mvc.perform(get("/api/packs"))),code,123,true,Map.of("PORCELAIN",3,"SILVER",2));
    }
    @Test void purchaseAndOpeningUseDistinctModelAndPurchaseIds() throws Exception {
        var u=player();u.setCreditBalance(100);users.saveAndFlush(u);var s=session(u);var p=packs.findByName("MEMORIES").orElseThrow();
        var initial=tree(mvc.perform(get("/api/inventory/packs").session(s)));assertEquals(3,initial.size());for(var row:initial){assertEquals(p.getId().intValue(),row.path("packId").asInt());assertEquals("UNOPENED",row.path("status").asText());}
        var acquired=tree(mvc.perform(post("/api/packs/"+p.getId()+"/buy").session(s).with(csrf())));long id=acquired.path("id").asLong();assertEquals(p.getId().intValue(),acquired.path("packId").asInt());assertEquals(0,acquired.path("credits").asInt());assertEquals(p.getId(),purchases.findById(id).orElseThrow().getPackId());
        var before=tree(mvc.perform(get("/api/inventory/packs").session(s)));assertEquals(4,before.size());assertEquals(p.getId().intValue(),find(before,"id",String.valueOf(id)).path("packId").asInt());
        var won=tree(mvc.perform(post("/api/inventory/packs/"+id+"/open").session(s).with(csrf())));assertEquals(5,won.size());var rarities=new HashMap<String,Integer>();Set<Integer> unique=new HashSet<>();for(var c:won){assertTrue(unique.add(c.path("id").asInt()));rarities.merge(c.path("rarity").asText(),1,Integer::sum);assertTrue(c.path("availableForDeck").asBoolean());}assertEquals(Map.of("PORCELAIN",4,"SILVER",1),rarities);
        var after=tree(mvc.perform(get("/api/inventory/packs").session(s)));assertEquals(3,after.size());for(var row:after)assertNotEquals(id,row.path("id").asLong());assertEquals("OPENED",purchases.findById(id).orElseThrow().getStatus());
    }
    @Test void packOwnershipAndDisabledModeArePreserved() throws Exception {
        var u=player();var outsider=player();var id=purchases.findByUserIdOrderByPurchasedAtDesc(u.getId()).getFirst().getId();
        problem(mvc.perform(post("/api/inventory/packs/"+id+"/open").session(session(outsider)).with(csrf())),404);
        var drawer=packs.findByName("DRAWER").orElseThrow();problem(mvc.perform(post("/api/packs/"+drawer.getId()+"/buy").session(session(u)).with(csrf())),400);
        assertEquals("UNOPENED",purchases.findById(id).orElseThrow().getStatus());assertEquals(3,purchases.findByUserIdOrderByPurchasedAtDesc(u.getId()).size());
    }
    @Test void generatedOpenApiDescribesNewContractsAndDisabledMode() throws Exception {
        var spec=tree(mvc.perform(get("/v3/api-docs")));var schemas=spec.path("components").path("schemas");
        assertEquals("int64",schemas.path("DeckSummary").path("properties").path("id").path("format").asText());
        assertTrue(schemas.path("CardData").path("properties").has("availableForDeck"));assertTrue(schemas.path("CollectionCardData").path("properties").has("availableQuantityForDeck"));
        assertTrue(schemas.path("PackData").path("properties").has("content"));assertTrue(schemas.has("PackContent"));assertTrue(schemas.path("PurchaseResult").path("properties").has("packId"));
        assertTrue(schemas.path("GameRules").path("properties").path("rarityLimits").has("additionalProperties"));assertTrue(spec.path("paths").path("/api/decks/validate").path("post").path("responses").path("409").path("content").has("application/problem+json"));
    }
}
