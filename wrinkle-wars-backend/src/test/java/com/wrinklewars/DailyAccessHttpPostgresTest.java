package com.wrinklewars;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.*;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Committed transactions, isolated PostgreSQL and HTTP identity resolution for daily attendance. */
@SpringBootTest @ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class DailyAccessHttpPostgresTest {
    @Autowired AuthService auth;
    @Autowired DailyAccessService dailyAccess;
    @Autowired UserAccountRepository users;
    @Autowired AccountService accounts;
    @Autowired RememberMeService remember;
    @Autowired EconomyService economy;
    @Autowired BackofficeArchiveService archive;
    @Autowired JdbcTemplate db;
    @Autowired WebApplicationContext context;
    private final List<Integer> created=new ArrayList<>();
    private static final String PASSWORD="LocalTest123!";
    private MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    @AfterEach void cleanup(){for(int id:created)users.findById(id).ifPresent(accounts::delete);}
    private LocalDate today(){return LocalDate.now(EconomyService.ROMA);}
    private UserAccount player(){
        String k="be99_"+UUID.randomUUID().toString().replace("-","");
        UserAccount u=auth.register(k+"@example.org",k,"Test","Player",PASSWORD);created.add(u.getId());return u;
    }
    private UserAccount fresh(Integer id){return users.findById(id).orElseThrow();}
    private MockHttpSession session(UserAccount u){
        MockHttpSession s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());
        s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;
    }
    private long count(int id){return db.queryForObject("select count(*) from user_daily_access where user_id=?",Long.class,id);}
    private void insert(int id,LocalDate day){db.update("insert into user_daily_access(user_id,access_date) values (?,?)",id,day);}
    // Simulate an existing session that last accessed on an earlier Rome date; no global clock changes.
    private void moveLastAccess(UserAccount u,LocalDate day){
        db.update("delete from user_daily_access where user_id=?",u.getId());insert(u.getId(),day);
        u=fresh(u.getId());u.setLastLoginAt(day.atTime(12,0).atZone(EconomyService.ROMA).toInstant());users.saveAndFlush(u);
    }
    @Test void registrationAndSameDayLoginsRecordExactlyOneDay() throws Exception {
        UserAccount u=player();auth.authenticate(u.getEmail(),PASSWORD);auth.authenticate(u.getEmail(),PASSWORD);
        mvc.perform(get("/api/auth/me").session(session(u))).andExpect(status().isOk());
        assertEquals(1L,count(u.getId()));assertTrue(dailyAccess.recorded(u.getId(),today()));
        assertEquals(1,fresh(u.getId()).getDailyStreak());assertEquals(0,fresh(u.getId()).getCreditBalance());
    }
    @Test void ordinarySessionFirstRequestNextDayAwardsOnce() throws Exception {
        UserAccount u=player();MockHttpSession s=session(u);moveLastAccess(u,today().minusDays(1));
        mvc.perform(get("/api/dashboard").session(s)).andExpect(status().isOk())
            .andExpect(jsonPath("$.streak").value(2)).andExpect(jsonPath("$.bestStreak").value(2))
            .andExpect(jsonPath("$.credits").value(3)).andExpect(jsonPath("$.dailyCredits").value(3))
            .andExpect(jsonPath("$.weeklyAccess.today").value(today().toString()))
            .andExpect(jsonPath("$.weeklyAccess.days.length()").value(7))
            .andExpect(jsonPath("$.weeklyAccess.days["+(today().getDayOfWeek().getValue()-1)+"].accessed").value(true));
        mvc.perform(get("/api/auth/me").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.credits").value(3));
        assertEquals(2L,count(u.getId()));assertEquals(3L,economy.dailyCredits(u.getId(),today()));
    }
    @Test void missedDayResetsSeriesWithoutReward() throws Exception {
        UserAccount u=player();u.setDailyStreak(5);users.saveAndFlush(u);moveLastAccess(u,today().minusDays(2));
        mvc.perform(get("/api/dashboard").session(session(u))).andExpect(status().isOk())
            .andExpect(jsonPath("$.streak").value(1)).andExpect(jsonPath("$.bestStreak").value(5))
            .andExpect(jsonPath("$.dailyCredits").value(0));
        assertEquals(2L,count(u.getId()));assertEquals(0,fresh(u.getId()).getCreditBalance());
    }
    @Test void legacySameDayObservationDoesNotAwardOrBackfill() throws Exception {
        UserAccount u=player();db.update("delete from user_daily_access where user_id=?",u.getId());
        u.setDailyStreak(8);users.saveAndFlush(u);
        mvc.perform(get("/api/dashboard").session(session(u))).andExpect(status().isOk())
            .andExpect(jsonPath("$.streak").value(8)).andExpect(jsonPath("$.dailyCredits").value(0));
        assertEquals(1L,count(u.getId()));assertTrue(dailyAccess.recorded(u.getId(),today()));
        assertEquals(0,fresh(u.getId()).getCreditBalance());
    }
    @Test void concurrentOrdinarySessionsAndRememberedRestoreAwardOnlyOnce() throws Exception {
        UserAccount u=player();var credential=remember.issue(u).orElseThrow();
        MockHttpSession first=session(u),second=session(u);moveLastAccess(u,today().minusDays(1));
        CountDownLatch ready=new CountDownLatch(3),go=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(3)) {
            Callable<Integer> a=()->{ready.countDown();if(!go.await(10,TimeUnit.SECONDS))throw new TimeoutException();return mvc.perform(get("/api/auth/me").session(first)).andReturn().getResponse().getStatus();};
            Callable<Integer> b=()->{ready.countDown();if(!go.await(10,TimeUnit.SECONDS))throw new TimeoutException();return mvc.perform(get("/api/auth/me").session(second)).andReturn().getResponse().getStatus();};
            Callable<Integer> c=()->{ready.countDown();if(!go.await(10,TimeUnit.SECONDS))throw new TimeoutException();return remember.restore(credential.token()).isPresent()?200:401;};
            var x=pool.submit(a);var y=pool.submit(b);var z=pool.submit(c);
            assertTrue(ready.await(10,TimeUnit.SECONDS));go.countDown();
            assertEquals(200,x.get(30,TimeUnit.SECONDS));assertEquals(200,y.get(30,TimeUnit.SECONDS));assertEquals(200,z.get(30,TimeUnit.SECONDS));
        }
        assertEquals(2L,count(u.getId()));UserAccount after=fresh(u.getId());
        assertEquals(2,after.getDailyStreak());assertEquals(3,after.getCreditBalance());assertEquals(3L,economy.dailyCredits(u.getId(),today()));
    }
    @Test void publicRequestsAndInvalidCsrfDoNotRecordAttendance() throws Exception {
        UserAccount u=player();MockHttpSession s=session(u);moveLastAccess(u,today().minusDays(1));
        mvc.perform(get("/api/cards").session(s)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/csrf").session(s)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").session(s)).andExpect(status().isForbidden());
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        assertFalse(dailyAccess.recorded(u.getId(),today()));assertEquals(0,fresh(u.getId()).getCreditBalance());
    }
    @Test void revokedSessionDoesNotRecordOrAward() throws Exception {
        UserAccount u=player();MockHttpSession s=session(u);moveLastAccess(u,today().minusDays(1));
        u=fresh(u.getId());u.setPasswordHash("synthetic-revoked-stamp");users.saveAndFlush(u);
        mvc.perform(get("/api/auth/me").session(s)).andExpect(status().isUnauthorized());
        assertFalse(dailyAccess.recorded(u.getId(),today()));assertEquals(0,fresh(u.getId()).getCreditBalance());
    }
    @Test void weekIsMondayToSundayAndAccountScopedAcrossYearAndDst(){
        UserAccount a=player(),b=player();LocalDate sunday=LocalDate.of(2026,1,4),monday=sunday.minusDays(6);
        insert(a.getId(),monday);insert(b.getId(),monday.plusDays(2));insert(a.getId(),sunday);
        var week=dailyAccess.week(a.getId(),sunday);
        assertEquals("2025-12-29",week.weekStart());assertEquals("2026-01-04",week.today());assertEquals(7,week.days().size());
        assertTrue(week.days().getFirst().accessed());assertFalse(week.days().get(2).accessed());assertTrue(week.days().getLast().accessed());
        var next=dailyAccess.week(a.getId(),sunday.plusDays(1));assertEquals("2026-01-05",next.weekStart());assertTrue(next.days().stream().noneMatch(d->d.accessed()));
        LocalDate dst=LocalDate.of(2026,3,29);insert(a.getId(),dst);
        assertEquals("2026-03-23",dailyAccess.week(a.getId(),dst).weekStart());assertTrue(dailyAccess.week(a.getId(),dst).days().getLast().accessed());
    }
    @Test void databaseRejectsDuplicateAndErasureCascadesWithoutPublicArchive(){
        UserAccount a=player(),b=player();int id=a.getId();
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->insert(id,today()));
        assertTrue(archive.tables().stream().noneMatch(t->"user_daily_access".equals(t.get("name"))));
        accounts.delete(a);assertEquals(0L,count(id));assertEquals(1L,count(b.getId()));
    }
    @Test void generatedOpenApiContainsTypedWeeklyAccess() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andExpect(jsonPath("$.components.schemas.DashboardResponse.properties.weeklyAccess").exists())
            .andExpect(jsonPath("$.components.schemas.WeeklyAccess.properties.days").exists())
            .andExpect(jsonPath("$.components.schemas.WeeklyAccessDay.properties.accessed.type").value("boolean"));
    }
}
