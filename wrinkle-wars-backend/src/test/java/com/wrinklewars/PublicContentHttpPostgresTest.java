package com.wrinklewars;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.StaticPage;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.RoleRepository;
import com.wrinklewars.repositories.StaticPageRepository;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.AuthService;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises public content and its selective migration on a disposable PostgreSQL database. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class PublicContentHttpPostgresTest {
    private static final String PUBLIC="/api/public/publications",STAFF="/api/backoffice/publications";
    private static final String SEED_MARKER="ww-faq-seed-v822",UPDATE_MARKER="ww-faq-be91-content";
    private static final String GROUP="Categoria test | Sezione test | Argomento test";
    @Autowired WebApplicationContext context;
    @Autowired StaticPageRepository pages;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired AuthService auth;
    @Autowired EntityManager em;
    @Autowired ObjectMapper json;
    @Autowired @Qualifier("originalFaq") CommandLineRunner originalFaq;
    @Autowired @Qualifier("contentFaqUpdate") CommandLineRunner contentFaqUpdate;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}

    private record Row(String slug,String title,String content,String group) {}
    private Map<String,Row> rows(String file)throws Exception{
        Map<String,Row> result=new LinkedHashMap<>();
        try(var in=new ClassPathResource(file).getInputStream()){
            for(String line:new String(in.readAllBytes(),StandardCharsets.UTF_8).split("\\R")){
                String[] c=line.split("\\t",-1);assertEquals(4,c.length);
                for(int i=0;i<c.length;i++)c[i]=new String(Base64.getDecoder().decode(c[i]),StandardCharsets.UTF_8);
                assertNull(result.put(c[0],new Row(c[0],c[1],c[2],c[3])));
            }
        }return result;
    }
    private StaticPage page(String slug){return pages.findBySlug(slug).orElseThrow();}
    private StaticPage faq(int n){return page("faq-original-"+n);}
    private void flush(){pages.flush();em.clear();}
    private long faqCount(){return pages.publicAt(Instant.now()).stream().filter(p->p.getSlug().startsWith("faq-")).count();}
    private void assertRow(Row r){var p=page(r.slug());assertEquals(r.title(),p.getTitle());assertEquals(r.content(),p.getContent());assertEquals(r.group(),p.getMetaDescription());}
    private void resetMarker(String marker){pages.findBySlug(marker).ifPresent(pages::delete);flush();}
    private void legacy(Row r){var p=page(r.slug());p.setTitle(r.title());p.setContent(r.content());p.setMetaDescription(r.group());p.setUpdatedAt(p.getCreatedAt());p.setPublishAt(null);p.setExpireAt(null);pages.save(p);}
    private MockHttpSession session(String role){
        String k="be91_"+UUID.randomUUID().toString().replace("-","");
        UserAccount u=auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");
        u.setRoleId(roles.findByNameIgnoreCase(role).orElseThrow().getId());u=users.saveAndFlush(u);
        var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;
    }
    private JsonNode publicRows()throws Exception{return json.readTree(mvc.perform(get(PUBLIC)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    private int index(JsonNode list,Integer id){for(int i=0;i<list.size();i++)if(list.get(i).path("id").asInt()==id)return i;return -1;}
    private StaticPage fixture(String slug,Instant created,Instant updated){
        var p=new StaticPage(slug,"Fixture question","Fixture answer");p.setCreatedAt(created);p.setUpdatedAt(updated);p.setMetaDescription(GROUP);return pages.saveAndFlush(p);
    }
    private String payload(String title,String answer,String group)throws Exception{return json.writeValueAsString(Map.of("kind","faq","title",title,"content",answer,"group",group));}

    @Test void freshSeedContainsAllOriginalRowsAndCoherentAnswers()throws Exception{
        var expected=rows("faq-original.tsv");assertEquals(228,expected.size());assertEquals(228,faqCount());
        for(var r:expected.values()){assertRow(r);assertEquals(3,r.group().split(" \\| ").length);}
        assertEquals(34,expected.values().stream().map(Row::group).distinct().count());
        assertTrue(faq(12).getContent().contains("Tre pacchetti"));
        assertTrue(faq(21).getContent().contains("30 minuti"));assertTrue(faq(21).getContent().contains("30 giorni"));
        assertTrue(faq(22).getContent().contains("15 minuti"));
        assertEquals(11,rows("faq-be91-previous.tsv").size());
        for(String marker:List.of(SEED_MARKER,"ww-faq-be94-registration","ww-faq-be95-trades",UPDATE_MARKER))assertTrue(pages.findBySlug(marker).isPresent());
    }
    @Test void originalSeedRunsOnceAndDoesNotRestoreWithdrawal()throws Exception{
        // Transactional reconstruction of an empty FAQ catalog, leaving other application data intact.
        pages.deleteAll(pages.publicAt(Instant.now()).stream().filter(p->p.getSlug().startsWith("faq-")).toList());
        resetMarker(SEED_MARKER);assertEquals(0,faqCount());originalFaq.run();flush();assertEquals(228,faqCount());
        var ids=pages.publicAt(Instant.now()).stream().filter(p->p.getSlug().startsWith("faq-")).map(StaticPage::getId).sorted().toList();
        originalFaq.run();flush();assertEquals(ids,pages.publicAt(Instant.now()).stream().filter(p->p.getSlug().startsWith("faq-")).map(StaticPage::getId).sorted().toList());
        pages.delete(faq(19));flush();originalFaq.run();flush();assertEquals(227,faqCount());assertTrue(pages.findBySlug("faq-original-19").isEmpty());
        for(String marker:List.of("ww-faq-be94-registration","ww-faq-be95-trades",UPDATE_MARKER))assertTrue(pages.findBySlug(marker).isPresent());
    }
    @Test void upgradeOnlyChangesUneditedPreviousRowsAndNeverRecreatesWithdrawals()throws Exception{
        var previous=rows("faq-be91-previous.tsv");var next=rows("faq-original.tsv");
        for(var r:previous.values())legacy(r);flush();resetMarker(UPDATE_MARKER);
        var edited=faq(19);edited.setContent("Risposta dello staff");edited.setMetaDescription(GROUP);edited.setUpdatedAt(Instant.now());pages.save(edited);
        pages.delete(faq(22));var unrelated=faq(12);Instant untouched=unrelated.getUpdatedAt();flush();
        Integer id=faq(21).getId();Instant created=faq(21).getCreatedAt();contentFaqUpdate.run();flush();
        for(var r:previous.values())if(!Set.of("faq-original-19","faq-original-22").contains(r.slug()))assertRow(next.get(r.slug()));
        assertEquals("Risposta dello staff",faq(19).getContent());assertEquals(GROUP,faq(19).getMetaDescription());assertTrue(pages.findBySlug("faq-original-22").isEmpty());
        assertEquals(id,faq(21).getId());assertEquals(created,faq(21).getCreatedAt());assertEquals(untouched,faq(12).getUpdatedAt());assertEquals(227,faqCount());assertTrue(pages.findBySlug(UPDATE_MARKER).isPresent());
        Instant updated=faq(21).getUpdatedAt();contentFaqUpdate.run();flush();assertEquals(updated,faq(21).getUpdatedAt());
    }
    @Test void upgradePreservesStaffTouchAndUnusualPublicationBounds()throws Exception{
        var previous=rows("faq-be91-previous.tsv");legacy(previous.get("faq-original-17"));legacy(previous.get("faq-original-21"));flush();resetMarker(UPDATE_MARKER);
        var touched=faq(17);touched.setUpdatedAt(touched.getCreatedAt().plusSeconds(10));pages.save(touched);
        var scheduled=faq(21);Instant bound=Instant.now().plusSeconds(600);scheduled.setPublishAt(bound);pages.save(scheduled);flush();
        contentFaqUpdate.run();flush();assertRow(previous.get("faq-original-17"));assertRow(previous.get("faq-original-21"));assertNotNull(faq(21).getPublishAt());assertTrue(pages.findBySlug(UPDATE_MARKER).isPresent());
    }
    @Test void originalRankAndNewFaqTieBreakDetermineOrder()throws Exception{
        var one=faq(1);one.setCreatedAt(Instant.now().plusSeconds(3600));pages.save(one);
        Instant tie=Instant.parse("2020-01-01T00:00:00Z");var a=fixture("faq-test-"+UUID.randomUUID(),tie,tie);var b=fixture("faq-test-"+UUID.randomUUID(),tie,tie);flush();
        var result=publicRows();assertEquals(one.getId().intValue(),result.get(0).path("id").asInt());assertEquals(faq(10).getId().intValue(),result.get(9).path("id").asInt());
        assertEquals(faq(228).getId().intValue(),result.get(227).path("id").asInt());assertEquals(228,index(result,a.getId()));assertEquals(229,index(result,b.getId()));
        for(int i=0;i<result.size();i++)assertEquals(i+1,result.get(i).path("order").asInt());assertEquals(result,publicRows());
    }
    @Test void publicContractPreservesGroupsAndHidesInternalFields()throws Exception{
        var result=publicRows();assertEquals(228,faqCount());var first=result.get(0);assertEquals(6,first.size());assertEquals("faq",first.path("kind").asText());assertEquals(faq(1).getMetaDescription(),first.path("group").asText());
        assertEquals(1,first.path("order").asInt());for(String field:List.of("slug","createdAt","updatedAt","publishAt","expireAt"))assertFalse(first.has(field));
        var authResult=mvc.perform(get(PUBLIC).session(session("USER"))).andExpect(status().isOk()).andReturn();assertEquals(result,json.readTree(authResult.getResponse().getContentAsString()));
    }
    @Test void authorizedStaffCreatesEditsAndWithdrawsFaq()throws Exception{
        var staff=session("DEVELOPER");var response=mvc.perform(post(STAFF).session(staff).with(csrf()).contentType("application/json").content(payload("Domanda staff","Risposta staff",GROUP))).andExpect(status().isOk()).andReturn();
        int id=json.readTree(response.getResponse().getContentAsString()).path("id").asInt();flush();var list=publicRows();int position=index(list,id);assertTrue(position>=228);assertEquals(GROUP,list.get(position).path("group").asText());
        String changed="Nuova categoria | Nuova sezione | Nuovo argomento";mvc.perform(put(STAFF+"/"+id).session(staff).with(csrf()).contentType("application/json").content(payload("Domanda aggiornata","Risposta aggiornata",changed))).andExpect(status().isOk());flush();
        var edited=publicRows();assertEquals(position,index(edited,id));assertEquals(changed,edited.get(position).path("group").asText());assertEquals("Risposta aggiornata",edited.get(position).path("content").asText());
        mvc.perform(delete(STAFF+"/"+id).session(staff).with(csrf())).andExpect(status().isNoContent());flush();assertEquals(-1,index(publicRows(),id));
    }
    @Test void normalAndAnonymousUsersCannotManageFaq()throws Exception{
        String body=payload("Test question","Test answer",GROUP);var user=session("USER");String path=STAFF+"/"+faq(1).getId();
        mvc.perform(post(STAFF).with(csrf()).contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post(STAFF).session(user).with(csrf()).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(put(path).session(user).with(csrf()).contentType("application/json").content(body)).andExpect(status().isForbidden());mvc.perform(delete(path).session(user).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(STAFF).session(session("DEVELOPER")).contentType("application/json").content(body)).andExpect(status().isForbidden());assertEquals(228,faqCount());
    }
    @Test void announcementWindowAndOrderingRemainUnchanged()throws Exception{
        Instant now=Instant.now(),early=now.minusSeconds(120),later=now.minusSeconds(60);var a=fixture("annuncio-test-"+UUID.randomUUID(),later,early);var b=fixture("annuncio-test-"+UUID.randomUUID(),early,later);var c=fixture("annuncio-test-"+UUID.randomUUID(),early,later);
        var future=fixture("annuncio-test-"+UUID.randomUUID(),now,now);future.setPublishAt(now.plusSeconds(600));pages.save(future);
        var expired=fixture("annuncio-test-"+UUID.randomUUID(),early,early);expired.setPublishAt(early);expired.setExpireAt(later);pages.save(expired);flush();
        var list=publicRows();assertTrue(index(list,a.getId())>=228);assertTrue(index(list,a.getId())<index(list,b.getId()));assertTrue(index(list,b.getId())<index(list,c.getId()));assertEquals(-1,index(list,future.getId()));assertEquals(-1,index(list,expired.getId()));
        assertEquals("annuncio",list.get(index(list,a.getId())).path("kind").asText());
    }
    @Test void swaggerDocumentsAdditiveOrder()throws Exception{
        var r=mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();var schema=json.readTree(r.getResponse().getContentAsString()).path("components").path("schemas").path("PublicationResponse").path("properties");
        assertEquals("integer",schema.path("order").path("type").asText());assertEquals("string",schema.path("group").path("type").asText());assertTrue(schema.path("kind").path("enum").isArray());
    }
}
