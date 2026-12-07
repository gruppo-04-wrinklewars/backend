package com.wrinklewars;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.*;
import java.time.Instant;
import java.time.LocalDate;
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

/** Fixed administrative HTTP contracts, scoped dynamic archives and preserved permission boundaries. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class BackofficeApiContractsHttpPostgresTest {
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired ElderCardRepository elders;
    @Autowired CardCatalogRepository cards;
    @Autowired CardPackRepository packs;
    @Autowired StaticPageRepository publications;
    @Autowired BackofficeAuditLogRepository audit;
    @Autowired PackPurchaseRepository purchases;
    @Autowired ObjectMapper json;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired RarityCatalogRepository rarities;
    @Autowired FactionCatalogRepository factions;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(String role){String key="be84b_"+UUID.randomUUID().toString().replace("-","");UserAccount u=auth.register(key+"@example.org",key,"Test","Player","LocalTest123!");u.setRoleId(roles.findByNameIgnoreCase(role).orElseThrow().getId());return users.saveAndFlush(u);}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private ResultActions problem(ResultActions r,int code) throws Exception {return r.andExpect(status().is(code)).andExpect(content().contentTypeCompatibleWith("application/problem+json")).andExpect(jsonPath("$.type").value("about:blank")).andExpect(jsonPath("$.status").value(code)).andExpect(jsonPath("$.title").isString()).andExpect(jsonPath("$.detail").isString());}
    @Test void identityDashboardAndRoles() throws Exception {
        problem(mvc.perform(get("/api/backoffice/me")),401);
        problem(mvc.perform(get("/api/backoffice/me").session(session(player("USER")))),403);
        for(String role:List.of("OWNER","ADMIN","DEVELOPER")){
            var u=player(role);var s=session(u);
            mvc.perform(get("/api/backoffice/me").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(3))).andExpect(jsonPath("$.role").value(role)).andExpect(jsonPath("$.id").value(u.getId()));
            var r=mvc.perform(get("/api/backoffice/dashboard").session(s).param("days","14")).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(14))).andExpect(jsonPath("$.days",hasSize(14))).andExpect(jsonPath("$.days[0]",aMapWithSize(4))).andReturn();
            var tree=json.readTree(r.getResponse().getContentAsString());assertEquals(LocalDate.now(EconomyService.ROMA),LocalDate.parse(tree.get("days").get(13).get("date").asText()));assertEquals(tree.get("newUsersToday").asLong(),tree.get("days").get(13).get("newUsers").asLong());
        }
        problem(mvc.perform(get("/api/backoffice/dashboard").session(session(player("ADMIN"))).param("days","8")),400);
    }
    @Test void archiveEnvelopeMetadataAndPrivacy() throws Exception {
        var dev=player("DEVELOPER");var u=player("USER");var s=session(dev);
        var response=mvc.perform(get("/api/backoffice/tables").session(s)).andExpect(status().isOk()).andReturn();
        var tables=json.readTree(response.getResponse().getContentAsString());var userTable=java.util.stream.StreamSupport.stream(tables.spliterator(),false).filter(x->x.get("name").asText().equals("users")).findFirst().orElseThrow();
        assertTrue(userTable.get("readOnly").asBoolean());assertFalse(userTable.get("allowCreate").asBoolean());assertFalse(userTable.get("allowDelete").asBoolean());
        Set<String> fields=new HashSet<>();userTable.get("fields").forEach(x->fields.add(x.get("name").asText()));assertTrue(fields.contains("id"));assertFalse(fields.contains("passwordHash"));assertFalse(fields.contains("avatarData"));
        Set<String> extra=new HashSet<>();userTable.get("computedFields").forEach(x->extra.add(x.get("name").asText()));assertEquals(Set.of("role","__canManage","__canAdjustCredits","__canGift"),extra);
        mvc.perform(get("/api/backoffice/data/users").session(s).param("id",u.getId().toString()).param("size","1")).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(5))).andExpect(jsonPath("$.items[0].role").value("USER")).andExpect(jsonPath("$.items[0].__canManage").value(true)).andExpect(jsonPath("$.items[0].__canGift").value(true)).andExpect(jsonPath("$.items[0].passwordHash").doesNotExist()).andExpect(jsonPath("$.totalPages").value(1));
        problem(mvc.perform(get("/api/backoffice/data/users").session(s).param("size","101")),400);
        problem(mvc.perform(get("/api/backoffice/data/cookie_preferences").session(s)),403);
    }
    @Test void genericWritesRemainForbidden() throws Exception {
        var u=player("USER");var s=session(player("OWNER"));long before=audit.count();int balance=u.getCreditBalance();
        problem(mvc.perform(post("/api/backoffice/data/users").session(s).with(csrf()).contentType("application/json").content("{}")),403);
        problem(mvc.perform(put("/api/backoffice/data/users/"+u.getId()).session(s).with(csrf()).contentType("application/json").content("{\"creditBalance\":99999}")),403);
        problem(mvc.perform(delete("/api/backoffice/data/users/"+u.getId()).session(s).with(csrf())),403);
        assertEquals(balance,users.findById(u.getId()).orElseThrow().getCreditBalance());assertEquals(before,audit.count());
    }
    @Test void typedCreditAdjustmentAndAudit() throws Exception {
        var u=player("USER");var admin=player("ADMIN");var s=session(admin);int before=u.getCreditBalance();
        mvc.perform(put("/api/backoffice/users/"+u.getId()+"/credits").session(s).with(csrf()).contentType("application/json").content("{\"amount\":\"20\",\"reason\":\"Synthetic credit\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(4))).andExpect(jsonPath("$.creditBalance").value(before+20)).andExpect(jsonPath("$.reason").value("Synthetic credit"));
        var r=mvc.perform(get("/api/backoffice/audit/page").session(s).param("actor",admin.getId().toString()).param("table","users").param("record",u.getId().toString())).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(5))).andExpect(jsonPath("$.items[0]",aMapWithSize(7))).andExpect(jsonPath("$.items[0].action").value("UPDATE")).andExpect(jsonPath("$.items[0].details").isString()).andReturn();
        assertDoesNotThrow(()->Instant.parse(json.readTree(r.getResponse().getContentAsString()).get("items").get(0).get("date").asText()));
        mvc.perform(get("/api/backoffice/audit").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$[0].date").isString());
    }
    @Test void hierarchyAndStrictPayloadsPreventMutations() throws Exception {
        var peer=player("ADMIN");var dev=player("DEVELOPER");var u=player("USER");var s=session(dev);int balance=peer.getCreditBalance();int originalRole=u.getRoleId();long before=audit.count();
        problem(mvc.perform(put("/api/backoffice/users/"+peer.getId()+"/credits").session(s).with(csrf()).contentType("application/json").content("{\"amount\":50,\"reason\":\"No permission\"}")),403);
        problem(mvc.perform(put("/api/backoffice/users/"+u.getId()+"/role").session(s).with(csrf()).contentType("application/json").content("{\"roleId\":"+dev.getRoleId()+"}")),403);
        problem(mvc.perform(put("/api/backoffice/users/"+u.getId()+"/active").session(session(peer)).with(csrf()).contentType("application/json").content("{\"active\":\"false\"}")),400);
        problem(mvc.perform(put("/api/backoffice/users/"+u.getId()+"/credits").session(s).with(csrf()).contentType("application/json").content("{\"amount\":1.5,\"reason\":\"Invalid\"}")),400);
        problem(mvc.perform(put("/api/backoffice/users/"+u.getId()+"/credits").session(s).with(csrf()).contentType("application/json").content("{\"amount\":5,\"reason\":\"Invalid\",\"creditBalance\":0}")),400);
        assertEquals(balance,users.findById(peer.getId()).orElseThrow().getCreditBalance());assertEquals(originalRole,users.findById(u.getId()).orElseThrow().getRoleId());assertTrue(users.findById(u.getId()).orElseThrow().isActive());assertEquals(before,audit.count());
    }
    @Test void giftRetainsNoContentAndInventory() throws Exception {
        var u=player("USER");var s=session(player("DEVELOPER"));var p=packs.findByName("MEMORIES").orElseThrow();int before=purchases.findByUserIdOrderByPurchasedAtDesc(u.getId()).size();
        mvc.perform(post("/api/backoffice/users/"+u.getId()+"/gift").session(s).with(csrf()).contentType("application/json").content("{\"packId\":"+p.getId()+",\"reason\":\"Synthetic gift\"}" )).andExpect(status().isNoContent()).andExpect(content().string(""));
        assertEquals(before+1,purchases.findByUserIdOrderByPurchasedAtDesc(u.getId()).size());
    }
    @Test void cardPatchPreservesOmissionAndExplicitNull() throws Exception {
        var s=session(player("DEVELOPER"));var elder=elders.findAll().stream().filter(ElderCard::isActive).findFirst().orElseThrow();var model=cards.findById(elder.getCardId()).orElseThrow();String originalImage=model.getImageUrl();
        String path="/api/backoffice/catalog/elder_cards/"+elder.getId();
        mvc.perform(put(path).session(s).with(csrf()).contentType("application/json").content("{\"description\":\"Synthetic description\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.cardId").value(elder.getCardId())).andExpect(jsonPath("$.description").value("Synthetic description")).andExpect(jsonPath("$.factionId").value(elder.getFactionId())).andExpect(jsonPath("$.effectCode").doesNotExist());
        mvc.perform(put(path).session(s).with(csrf()).contentType("application/json").content("{\"description\":null}")).andExpect(status().isOk()).andExpect(jsonPath("$.description").value(nullValue()));
        assertNull(cards.findById(model.getId()).orElseThrow().getDescription());assertEquals(originalImage,cards.findById(model.getId()).orElseThrow().getImageUrl());
    }
    @Test void packPatchKeepsStableKeysAndDynamicCode() throws Exception {
        var p=packs.findByName("MEMORIES").orElseThrow();var s=session(player("ADMIN"));int price=p.getPriceCredits();
        mvc.perform(put("/api/backoffice/packs/"+p.getId()).session(s).with(csrf()).contentType("application/json").content("{\"description\":\"Synthetic description\"}")).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(10))).andExpect(jsonPath("$.name").value("MEMORIES")).andExpect(jsonPath("$.priceCredits").value(price)).andExpect(jsonPath("$.quantities").doesNotExist()).andExpect(jsonPath("$.updatedAt").isString());
        assertEquals(price,packs.findById(p.getId()).orElseThrow().getPriceCredits());
    }
    @Test void publicationWindowOmittedVersusCleared() throws Exception {
        var s=session(player("DEVELOPER"));String end=Instant.now().plusSeconds(1200).toString();
        var created=mvc.perform(post("/api/backoffice/publications").session(s).with(csrf()).contentType("application/json").content("{\"kind\":\"annuncio\",\"title\":\"Synthetic\",\"content\":\"Test\",\"expireAt\":\""+end+"\"}")).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(9))).andExpect(jsonPath("$.expireAt").isString()).andReturn();
        int id=json.readTree(created.getResponse().getContentAsString()).get("id").asInt();String path="/api/backoffice/publications/"+id;
        mvc.perform(put(path).session(s).with(csrf()).contentType("application/json").content("{\"kind\":\"annuncio\",\"title\":\"Synthetic updated\",\"content\":\"Test\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.expireAt").isString());assertNotNull(publications.findById(id).orElseThrow().getExpireAt());
        mvc.perform(put(path).session(s).with(csrf()).contentType("application/json").content("{\"kind\":\"annuncio\",\"title\":\"Synthetic updated\",\"content\":\"Test\",\"expireAt\":null}")).andExpect(status().isOk()).andExpect(jsonPath("$.expireAt").value(nullValue()));assertNull(publications.findById(id).orElseThrow().getExpireAt());
        mvc.perform(delete(path).session(s).with(csrf())).andExpect(status().isNoContent()).andExpect(content().string(""));
    }
    @Test void ticketsTypedPageReplyStatusAndScope() throws Exception {
        var u=player("ADMIN");var s=session(u);var dev=session(player("DEVELOPER"));
        var created=mvc.perform(post("/api/support/messages").session(s).with(csrf()).contentType("application/json").content("{\"type\":\"SUPPORT\",\"subject\":\"Test subject\",\"message\":\"A synthetic message\"}")).andExpect(status().isOk()).andReturn();
        long id=json.readTree(created.getResponse().getContentAsString()).get("ticketId").asLong();String path="/api/backoffice/tickets/"+id;
        problem(mvc.perform(post(path+"/reply").session(dev).with(csrf()).contentType("application/json").content("{\"message\":\"No permission\"}")),403);
        problem(mvc.perform(post(path+"/reply").session(s).with(csrf()).contentType("application/json").content("{\"message\":null}")),400);
        mvc.perform(post(path+"/reply").session(s).with(csrf()).contentType("application/json").content("{\"message\":\"Synthetic reply\"}")).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(2))).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        mvc.perform(patch(path+"/status").session(s).with(csrf()).contentType("application/json").content("{\"status\":\"RESOLVED\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"));
        var result=mvc.perform(get("/api/backoffice/tickets/page").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(5))).andReturn();
        var ticket=java.util.stream.StreamSupport.stream(json.readTree(result.getResponse().getContentAsString()).get("items").spliterator(),false).filter(x->x.get("id").asLong()==id).findFirst().orElseThrow();
        assertEquals("RESOLVED",ticket.get("status").asText());assertEquals("Synthetic reply",ticket.get("replies").get(0).get("text").asText());
    }
    @Test void protocolErrorsHaveLocalizedBodiesAndPreserveAllowHeader() throws Exception {
        var s=session(player("ADMIN"));
        problem(mvc.perform(post("/api/backoffice/me").session(s).with(csrf())),405).andExpect(header().string("Allow",containsString("GET"))).andExpect(jsonPath("$.detail").value("Metodo HTTP non consentito"));
        problem(mvc.perform(put("/api/backoffice/users/1/credits").session(s).with(csrf()).contentType("text/plain").content("bad")),415).andExpect(jsonPath("$.detail").value("Formato della richiesta non supportato"));
        problem(mvc.perform(get("/api/backoffice/me").session(s).accept("text/csv")),406).andExpect(jsonPath("$.detail").value("Formato della risposta non disponibile"));
    }
    @Test void createCardSubtypesExposeOnlyTheirOwnFields() throws Exception {
        var s=session(player("DEVELOPER"));var rarity=rarities.findByNameIgnoreCase("PORCELAIN").orElseThrow();var faction=factions.findAll().getFirst();
        String key="Synthetic_"+UUID.randomUUID().toString().replace("-","");
        var elder=Map.of("name",key,"imageUrl","https://example.org/card.png","rarityId",rarity.getId(),"factionId",faction.getId(),"atk",rarity.getAtkMax(),"hp",rarity.getHpMax(),"active",false);
        mvc.perform(post("/api/backoffice/catalog/elder_cards").session(s).with(csrf()).contentType("application/json").content(json.writeValueAsString(elder))).andExpect(status().isOk()).andExpect(jsonPath("$.name").value(key)).andExpect(jsonPath("$.cardId").isNumber()).andExpect(jsonPath("$.rarityId").value(rarity.getId())).andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.effectCode").doesNotExist());
        int category=em.createQuery("select c from ConsumableCategory c",ConsumableCategory.class).setMaxResults(1).getSingleResult().getId();
        var consumable=Map.of("name",key+"_C","imageUrl","https://example.org/card.png","categoryId",category,"effectCode",key.toUpperCase(Locale.ROOT),"effectText","Synthetic effect","active",false);
        mvc.perform(post("/api/backoffice/catalog/consumable_cards").session(s).with(csrf()).contentType("application/json").content(json.writeValueAsString(consumable))).andExpect(status().isOk()).andExpect(jsonPath("$.name").value(key+"_C")).andExpect(jsonPath("$.consumableCategoryId").value(category)).andExpect(jsonPath("$.effectCode").value(key.toUpperCase(Locale.ROOT))).andExpect(jsonPath("$.factionId").doesNotExist());
    }
    @Test void createPackRetainsDynamicComposition() throws Exception {
        var s=session(player("DEVELOPER"));var rarity=rarities.findByNameIgnoreCase("PORCELAIN").orElseThrow();String code="BE84B_"+UUID.randomUUID().toString().replace("-","").toUpperCase(Locale.ROOT);
        var body=Map.of("name",code,"priceCredits",20,"imageUrl","https://example.org/pack.png","mode","BASE","quantities",Map.of(rarity.getId().toString(),5),"active",false);
        var r=mvc.perform(post("/api/backoffice/packs").session(s).with(csrf()).contentType("application/json").content(json.writeValueAsString(body))).andExpect(status().isOk()).andExpect(jsonPath("$.name").value(code)).andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.priceCredits").value(20)).andReturn();
        assertEquals(5,json.readTree(r.getResponse().getContentAsString()).get("quantities").get(rarity.getId().toString()).asInt());assertTrue(packs.findByName(code).isPresent());
    }
    @Test void roleAndActivationKeepExistingResultFields() throws Exception {
        var u=player("USER");var s=session(player("ADMIN"));int newRole=roles.findByNameIgnoreCase("DEVELOPER").orElseThrow().getId();
        mvc.perform(put("/api/backoffice/users/"+u.getId()+"/role").session(s).with(csrf()).contentType("application/json").content("{\"roleId\":"+newRole+"}")).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(3))).andExpect(jsonPath("$.roleId").value(newRole));
        mvc.perform(put("/api/backoffice/users/"+u.getId()+"/active").session(s).with(csrf()).contentType("application/json").content("{\"active\":false}")).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(3))).andExpect(jsonPath("$.active").value(false));
        assertFalse(users.findById(u.getId()).orElseThrow().isActive());
    }
    @Test void generatedOpenApiDescribesAdminSchemasAndForbiddenWrites() throws Exception {
        var r=mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath("$.info.version").value("8.4.0")).andReturn();
        var spec=json.readTree(r.getResponse().getContentAsString());var schemas=spec.path("components").path("schemas");
        for(String name:List.of("BackofficeMe","BackofficeDashboard","StatisticsDay","ArchiveTable","ArchiveField","ArchiveComputedField","ArchivePage","BackofficeTicket","BackofficeTicketPage","AuditPage","AuditItem","CreditMutation","AccountMutation","CardCreateRequest","CardEditRequest","PackCreated","PackEdited","PublicationMutation","PublicationRequest","CreditRequest","ApiProblem"))assertTrue(schemas.has(name),name);
        assertFalse(schemas.path("CreditRequest").path("properties").has("supplied"));assertTrue(schemas.path("CreditRequest").path("properties").has("amount"));
        var paths=spec.path("paths");var writes=paths.path("/api/backoffice/data/{table}/{id}").path("put").path("responses");assertTrue(writes.has("403"));assertFalse(writes.has("200"));
        assertTrue(paths.path("/api/backoffice/users/{id}/credits").path("put").path("responses").path("415").path("content").has("application/problem+json"));assertFalse(paths.path("/api/backoffice/users/{id}/gift").path("post").path("responses").path("204").has("content"));
    }
}
