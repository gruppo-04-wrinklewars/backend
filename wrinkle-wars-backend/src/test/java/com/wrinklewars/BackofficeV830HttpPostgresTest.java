package com.wrinklewars;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;
/** Exercises authenticated HTTP requests, CSRF, filters, exports, maintenance, publication windows and dashboard statistics on PostgreSQL. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class BackofficeV830HttpPostgresTest {
 @Autowired WebApplicationContext context;
 @Autowired AuthService auth;
 @Autowired UserAccountRepository users;
 @Autowired RoleRepository roles;
 @Autowired BackofficeManagementService management;
 @Autowired StaticPageRepository publications;
 @Autowired MaintenanceService maintenance;
 @Autowired BackofficeArchiveService archive;
 @Autowired ElderCardRepository elders;
 @Autowired CardCatalogRepository cards;
 @Autowired CardPackRepository packCatalog;
 @Autowired PackPurchaseRepository purchases;
 @Autowired BackofficeStatisticsService statistics;
 MockMvc mvc;
 @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
 UserAccount player(String role){String key="http_"+UUID.randomUUID().toString().replace("-","");UserAccount u=auth.register(key+"@example.org",key,"Test","Player","LocalTest123!",true,true,AuthService.PRIVACY_POLICY_VERSION);u.setRoleId(roles.findByNameIgnoreCase(role).orElseThrow().getId());return users.saveAndFlush(u);}
 MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
 String window(){return "{\"endsAt\":\""+Instant.now().plusSeconds(120)+"\",\"message\":\"Manutenzione di prova\"}";}
 @Test void privateDashboardRequiresAuthentication() throws Exception {mvc.perform(get("/api/backoffice/dashboard")).andExpect(status().isUnauthorized());}
 @Test void userCannotReadDashboardOrExport() throws Exception {var s=session(player("USER"));mvc.perform(get("/api/backoffice/dashboard").session(s)).andExpect(status().isForbidden());mvc.perform(get("/api/backoffice/export/users").session(s)).andExpect(status().isForbidden());}
 @Test void allStaffReadDashboard() throws Exception {for(String role:List.of("OWNER","ADMIN","DEVELOPER")){mvc.perform(get("/api/backoffice/dashboard").session(session(player(role)))).andExpect(status().isOk()).andExpect(jsonPath("$.days.length()").value(7)).andExpect(jsonPath("$.onlineUsers").isNumber()).andExpect(jsonPath("$.runningBattles").isNumber());}}
 @Test void filtersCombineBeforePaging() throws Exception {var s=session(player("DEVELOPER"));var u=player("USER");mvc.perform(get("/api/backoffice/data/users").session(s).param("id",u.getId().toString()).param("nickname",u.getUsername()).param("role","USER").param("state","active").param("size","1")).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].id").value(u.getId())).andExpect(jsonPath("$.items[0].passwordHash").doesNotExist());mvc.perform(get("/api/backoffice/data/users").session(s).param("id",u.getId().toString()).param("role","OWNER")).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));}
 @Test void invalidFilterRejected() throws Exception {var s=session(player("ADMIN"));mvc.perform(get("/api/backoffice/data/users").session(s).param("passwordHash","test")).andExpect(status().isBadRequest());}
 @Test void csvIncludesAllowedUserAndExcludesPeerAndSecrets() throws Exception {var dev=player("DEVELOPER");var peer=player("DEVELOPER");var user=player("USER");var s=session(dev);mvc.perform(get("/api/backoffice/export/users").session(s).param("id",user.getId().toString())).andExpect(status().isOk()).andExpect(header().string("Content-Type",containsString("text/csv"))).andExpect(content().string(containsString(user.getUsername()))).andExpect(content().string(not(containsString(user.getEmail())))).andExpect(content().string(not(containsString("passwordHash"))));mvc.perform(get("/api/backoffice/export/users").session(s).param("id",peer.getId().toString())).andExpect(status().isOk()).andExpect(content().string(not(containsString(peer.getUsername()))));}
 @Test void maintenanceRequiresCsrf() throws Exception {mvc.perform(put("/api/backoffice/maintenance").session(session(player("OWNER"))).contentType("application/json").content(window())).andExpect(status().isForbidden());}
 @Test void developerCannotScheduleMaintenance() throws Exception {mvc.perform(put("/api/backoffice/maintenance").with(csrf()).session(session(player("DEVELOPER"))).contentType("application/json").content(window())).andExpect(status().isForbidden());}
 @Test void maintenanceBlocksActualShopRequestAndCanBeCancelled() throws Exception {var admin=session(player("ADMIN"));var user=session(player("USER"));mvc.perform(put("/api/backoffice/maintenance").with(csrf()).session(admin).contentType("application/json").content(window())).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));mvc.perform(post("/api/shop/purchase").with(csrf()).session(user).contentType("application/json").content("{\"pack\":\"MEMORIES\"}")).andExpect(status().isServiceUnavailable());mvc.perform(get("/api/packs").session(user)).andExpect(status().isOk());mvc.perform(delete("/api/backoffice/maintenance").with(csrf()).session(admin)).andExpect(status().isNoContent());mvc.perform(get("/api/public/maintenance")).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));}
 @Test void announcementWindowPersistsAndPublicApiFilters() throws Exception {int actor=player("DEVELOPER").getId();Instant now=Instant.now();String title="Schedule_"+UUID.randomUUID();var future=management.publication(actor,null,Map.of("kind","annuncio","title",title,"content","Test","publishAt",now.plusSeconds(600).toString()));int id=((Number)future.get("id")).intValue();assertNotNull(publications.findById(id).orElseThrow().getPublishAt());mvc.perform(get("/api/public/publications")).andExpect(status().isOk()).andExpect(content().string(not(containsString(title))));management.publication(actor,id,Map.of("kind","annuncio","title",title,"content","Test","publishAt",now.minusSeconds(30).toString(),"expireAt",now.plusSeconds(600).toString()));mvc.perform(get("/api/public/publications")).andExpect(status().isOk()).andExpect(content().string(containsString(title)));management.publication(actor,id,Map.of("kind","annuncio","title",title,"content","Test","publishAt",now.minusSeconds(60).toString(),"expireAt",now.minusSeconds(30).toString()));mvc.perform(get("/api/public/publications")).andExpect(status().isOk()).andExpect(content().string(not(containsString(title))));}
 @Test void loginSessionAndLogoutAreVerifiedThroughHttp() throws Exception {
   UserAccount user=player("USER");
   var result=mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json").content("{\"email\":\""+user.getEmail()+"\",\"password\":\"LocalTest123!\"}")).andExpect(status().isOk()).andReturn();
   var s=(MockHttpSession)result.getRequest().getSession(false);assertNotNull(s);
   mvc.perform(get("/api/auth/me").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(user.getId()));
   mvc.perform(post("/api/auth/logout").with(csrf()).session(s)).andExpect(status().isNoContent());assertTrue(s.isInvalid());
 }
 @Test void cardFiltersRespectNameRarityFactionAndStatus() throws Exception {
   var s=session(player("ADMIN"));var card=elders.findAll().stream().filter(ElderCard::isActive).findFirst().orElseThrow();
   var model=cards.findById(card.getCardId()).orElseThrow();
   mvc.perform(get("/api/backoffice/data/elder_cards").session(s).param("id",card.getId().toString()).param("name",model.getName()).param("rarityId",card.getRarityId().toString()).param("factionId",card.getFactionId().toString()).param("state","active")).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].name").value(model.getName()));
 }
 private long paidOn(String day){return ((List<?>)statistics.dashboard().get("days")).stream().map(x->(Map<?,?>)x).filter(x->day.equals(x.get("date"))).mapToLong(x->((Number)x.get("paidPacks")).longValue()).findFirst().orElseThrow();}
 @Test void paidPacksExcludeFreeAssignments() {
   var user=player("USER");int pack=packCatalog.findByName("MEMORIES").orElseThrow().getId();
   var date=java.time.LocalDate.now(EconomyService.ROMA).minusDays(1);var yesterday=date.atTime(12,0).atZone(EconomyService.ROMA).toInstant();long before=paidOn(date.toString());
   var paid=new PackPurchase(user.getId(),pack,100);paid.setPurchasedAt(yesterday);purchases.saveAndFlush(paid);
   var free=new PackPurchase(user.getId(),pack,0);free.setPurchasedAt(yesterday);purchases.saveAndFlush(free);
   assertEquals(before+1,paidOn(date.toString()));
 }
}
