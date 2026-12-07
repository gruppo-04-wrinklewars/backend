package com.wrinklewars;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import com.wrinklewars.security.SessionIdentityService;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.UUID;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Tests additive dashboard economy fields and the durable login record using disposable PostgreSQL. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class DashboardEconomyPostgresTest {
    @Autowired AuthService auth;
    @Autowired EconomyService economy;
    @Autowired UserAccountRepository users;
    @Autowired TransactionTypeRepository types;
    @Autowired CreditTransactionRepository ledger;
    @Autowired EntityManager em;
    @Autowired WebApplicationContext context;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(){String k="be88_"+UUID.randomUUID().toString().replace("-","");return auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private void movement(UserAccount u,String kind,int amount,Instant time){
        var t=new CreditTransaction();t.setUserId(u.getId());
        t.setTransactionTypeId(types.findAll().stream().filter(x->x.getName().equals(kind)).findFirst().orElseThrow().getId());
        t.setAmount(amount);t.setCreatedAt(time);ledger.saveAndFlush(t);
    }
    private UserAccount fresh(int id){em.flush();em.clear();return users.findById(id).orElseThrow();}
    private Instant start(LocalDate day){return day.atStartOfDay(EconomyService.ROMA).toInstant();}
    @Test void registrationStartsRecordAtOne(){var u=fresh(player().getId());assertEquals(1,u.getDailyStreak());assertEquals(1,u.getBestStreak());}
    @Test void consecutiveLoginRaisesRecordAndAwardsOnlyOnce(){
        var u=player();int id=u.getId();String email=u.getEmail();u.setDailyStreak(4);u.setLastLoginAt(ZonedDateTime.now(EconomyService.ROMA).minusDays(1).toInstant());users.saveAndFlush(u);em.clear();
        auth.authenticate(email,"LocalTest123!");auth.authenticate(email,"LocalTest123!");
        u=fresh(id);assertEquals(5,u.getDailyStreak());assertEquals(5,u.getBestStreak());assertEquals(3,u.getCreditBalance());
        assertEquals(3L,economy.dailyCredits(id,LocalDate.now(EconomyService.ROMA)));
    }
    @Test void missedDayResetsCurrentButPreservesRecord(){
        var u=player();int id=u.getId();String email=u.getEmail();u.setDailyStreak(9);u.setLastLoginAt(ZonedDateTime.now(EconomyService.ROMA).minusDays(2).toInstant());users.saveAndFlush(u);em.clear();
        auth.authenticate(email,"LocalTest123!");u=fresh(id);assertEquals(1,u.getDailyStreak());assertEquals(9,u.getBestStreak());assertEquals(0,u.getCreditBalance());
    }
    @Test void legacyBackfillIsIdempotentAndDoesNotLowerRecord(){
        var u=player();int id=u.getId();u.setDailyStreak(7);users.saveAndFlush(u);em.clear();
        em.createNativeQuery("update users set best_streak=0 where id=:id").setParameter("id",id).executeUpdate();
        assertTrue(users.initializeBestStreak()>=1);assertEquals(7,fresh(id).getBestStreak());
        assertEquals(0,users.initializeBestStreak());u=users.findById(id).orElseThrow();u.setDailyStreak(1);users.saveAndFlush(u);
        assertEquals(0,users.initializeBestStreak());assertEquals(7,fresh(id).getBestStreak());
    }
    @Test void positiveDailyRewardsUseRomeDayAndOnlyViewingAccount(){
        var u=player();var other=player();var day=LocalDate.of(2026,3,29);var from=start(day);var to=start(day.plusDays(1));assertEquals(23,Duration.between(from,to).toHours());
        movement(u,"DAILY_LOGIN",3,from);movement(u,"CHALLENGE_REWARD",10,to.minusSeconds(1));movement(u,"DAILY_LOGIN",5,from.minusSeconds(1));movement(u,"CHALLENGE_REWARD",6,to);
        movement(u,"STAFF_ADJUSTMENT",500,from);movement(u,"PACK_PURCHASE",-100,from);movement(u,"CHALLENGE_REWARD",-2,from);movement(other,"DAILY_LOGIN",30,from);
        assertEquals(13L,economy.dailyCredits(u.getId(),day));assertEquals(30L,economy.dailyCredits(other.getId(),day));assertEquals(6L,economy.dailyCredits(u.getId(),day.plusDays(1)));
    }
    @Test void autumnDayIncludesBothRepeatedHours(){
        var u=player();var day=LocalDate.of(2026,10,25);var from=start(day);var to=start(day.plusDays(1));assertEquals(25,Duration.between(from,to).toHours());
        movement(u,"CHALLENGE_REWARD",4,from.plusSeconds(7200));movement(u,"CHALLENGE_REWARD",6,from.plusSeconds(10800));movement(u,"DAILY_LOGIN",3,to.minusSeconds(1));movement(u,"DAILY_LOGIN",3,to);
        assertEquals(13L,economy.dailyCredits(u.getId(),day));
    }
    @Test void dashboardExposesNewFieldsWithoutChangingCreditsOrStreakContract() throws Exception {
        var u=player();u.setDailyStreak(6);u.setDailyStreak(2);users.saveAndFlush(u);movement(u,"DAILY_LOGIN",3,Instant.now());
        var s=session(u);mvc.perform(get("/api/dashboard").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.streak").value(2)).andExpect(jsonPath("$.bestStreak").value(6)).andExpect(jsonPath("$.dailyCredits").value(3)).andExpect(jsonPath("$.maxRewardedMatches").value(3)).andExpect(jsonPath("$.credits").value(0)).andExpect(jsonPath("$.packsToOpen").doesNotExist());
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/streak").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.streak").value(2));
    }
}
