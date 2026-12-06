package com.wrinklewars;

import com.wrinklewars.entities.PrivacyAcceptance;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.AuthService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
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

/** Verifies registration without mandatory policy fields and the narrowly scoped FAQ upgrade. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class RegistrationHttpPostgresTest {
    @Autowired WebApplicationContext context;
    @Autowired UserAccountRepository users;
    @Autowired CardInstanceRepository instances;
    @Autowired DeckRepository decks;
    @Autowired PackPurchaseRepository purchases;
    @Autowired CardPackRepository packCatalog;
    @Autowired PasswordEncoder encoder;
    @Autowired AuthService auth;
    @Autowired EntityManager em;
    @Autowired StaticPageRepository pages;
    @Autowired @Qualifier("registrationFaqUpdate") CommandLineRunner faqUpdate;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private String key(){return "be94_"+UUID.randomUUID().toString().replace("-","");}
    private String payload(String email,String nick,String password){return "{\"email\":\""+email+"\",\"displayName\":\""+nick+"\",\"name\":\"Mario\",\"surname\":\"Rossi\",\"password\":\""+password+"\"}";}
    private long acceptances(int id){return ((Number)em.createNativeQuery("SELECT count(*) FROM privacy_acceptances WHERE user_id=:id").setParameter("id",id).getSingleResult()).longValue();}
    @Test void registrationCreatesSessionAndStarterWithoutAcknowledgement() throws Exception {
        String legacy=key();var historical=auth.register(legacy+"@example.org",legacy,"Test","Player","LocalTest123!");
        em.persist(new PrivacyAcceptance(historical.getId(),"legacy-test-version"));em.flush();
        String nick=key(),mail=nick+"@example.org";
        var result=mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(payload(mail,nick,"LocalTest123!")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value(nick)).andReturn();
        var u=users.findByEmailIgnoreCase(mail).orElseThrow();int id=u.getId();
        var session=(MockHttpSession)result.getRequest().getSession(false);assertNotNull(session);
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        assertTrue(encoder.matches("LocalTest123!",u.getPasswordHash()));assertNotEquals("LocalTest123!",u.getPasswordHash());
        var cards=instances.findByUserId(id);assertEquals(15,cards.size());assertEquals(15,cards.stream().map(c->c.getCardId()).distinct().count());
        var starter=decks.findByUserIdOrderByUpdatedAtDesc(id);assertEquals(1,starter.size());assertEquals("Starter del Tramonto",starter.getFirst().getName());
        int memories=packCatalog.findByName("MEMORIES").orElseThrow().getId();
        var packs=purchases.findByUserIdOrderByPurchasedAtDesc(id);assertEquals(3,packs.size());
        assertTrue(packs.stream().allMatch(p->p.getPackId()==memories&&p.getCreditsSpent()==0&&"UNOPENED".equals(p.getStatus())));
        assertEquals(0,acceptances(id));assertEquals(1,acceptances(historical.getId()));
    }
    @Test void duplicateEmailDoesNotAllocateResources() throws Exception {
        String nick=key(),mail=nick+"@example.org";var u=auth.register(mail,nick,"Test","Player","LocalTest123!");String other=key();
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(payload(mail,other,"LocalTest123!"))).andExpect(status().isConflict());
        assertFalse(users.existsByUsernameIgnoreCase(other));assertEquals(15,instances.findByUserId(u.getId()).size());assertEquals(3,purchases.findByUserIdOrderByPurchasedAtDesc(u.getId()).size());
    }
    @Test void invalidPasswordDoesNotCreateAccount() throws Exception {
        String nick=key(),mail=nick+"@example.org";
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(payload(mail,nick,"short"))).andExpect(status().isBadRequest());
        assertFalse(users.existsByEmailIgnoreCase(mail));
    }
    @Test void registrationStillRequiresCsrf() throws Exception {
        String nick=key(),mail=nick+"@example.org";
        mvc.perform(post("/api/auth/register").contentType("application/json").content(payload(mail,nick,"LocalTest123!"))).andExpect(status().isForbidden());
        assertFalse(users.existsByEmailIgnoreCase(mail));
    }
    @Test void generatedOpenApiDescribesFiveRegistrationFields() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['/api/auth/register'].post").exists())
            .andExpect(jsonPath("$.paths['/api/auth/policy-version']").doesNotExist())
            .andExpect(jsonPath("$.components.schemas.RegistrationRequest.properties",org.hamcrest.Matchers.aMapWithSize(5)))
            .andExpect(jsonPath("$.components.schemas.RegistrationRequest.properties.email").exists())
            .andExpect(jsonPath("$.components.schemas.RegistrationRequest.properties.displayName").exists())
            .andExpect(jsonPath("$.components.schemas.RegistrationRequest.properties.name").exists())
            .andExpect(jsonPath("$.components.schemas.RegistrationRequest.properties.surname").exists())
            .andExpect(jsonPath("$.components.schemas.RegistrationRequest.properties.password").exists());
    }
    @Test void faqUpgradePreservesStaffEditsAndWithdrawalsAndDoesNotRepeat() throws Exception {
        final String marker="ww-faq-be94-registration";
        assertTrue(pages.findBySlug(marker).isPresent());
        assertEquals(228,pages.publicAt(Instant.now()).stream().filter(p->p.getSlug().startsWith("faq-")).count());
        var old=pages.findBySlug("faq-original-1").orElseThrow();String current=old.getContent();
        assertTrue(current.contains("facoltativi"));
        // Emulate the exact unedited legacy row, a staff-edited row and a withdrawn row.
        old.setContent("Apri Registrazione, inserisci nickname, email e password, leggi l’informativa nel modale e conferma prima di inviare.");old.setUpdatedAt(old.getCreatedAt());pages.save(old);
        var edited=pages.findBySlug("faq-original-2").orElseThrow();edited.setTitle("Staff fixture");edited.setContent("Staff-edited answer");edited.setUpdatedAt(Instant.now());pages.save(edited);
        pages.delete(pages.findBySlug("faq-original-24").orElseThrow());pages.delete(pages.findBySlug(marker).orElseThrow());pages.flush();
        faqUpdate.run();pages.flush();em.clear();
        assertEquals(current,pages.findBySlug("faq-original-1").orElseThrow().getContent());
        assertEquals("Staff-edited answer",pages.findBySlug("faq-original-2").orElseThrow().getContent());
        assertTrue(pages.findBySlug("faq-original-24").isEmpty());assertTrue(pages.findBySlug(marker).isPresent());
        Instant updated=pages.findBySlug("faq-original-1").orElseThrow().getUpdatedAt();
        faqUpdate.run();pages.flush();em.clear();
        assertEquals(updated,pages.findBySlug("faq-original-1").orElseThrow().getUpdatedAt());
        assertEquals(227,pages.publicAt(Instant.now()).stream().filter(p->p.getSlug().startsWith("faq-")).count());
    }
}
