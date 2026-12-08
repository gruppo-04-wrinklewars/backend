package com.wrinklewars;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.*;
import com.wrinklewars.services.*;
import jakarta.servlet.http.Cookie;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** End-to-end HTTP contracts on committed PostgreSQL transactions, without a real browser or account. */
@SpringBootTest @ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class RememberMeHttpPostgresTest {
    private static final String PASSWORD="LocalTest123!";
    @Autowired AuthService auth;
    @Autowired RememberMeService remember;
    @Autowired UserAccountRepository users;
    @Autowired RememberMeTokenRepository tokens;
    @Autowired RoleRepository roles;
    @Autowired AccountService accounts;
    @Autowired PasswordResetService resets;
    @Autowired BackofficeManagementService management;
    @Autowired SessionIdentityService identity;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired WebApplicationContext context;
    private final List<Integer> created=new ArrayList<>();
    private final List<Long> supportTickets=new ArrayList<>();
    private MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    @AfterEach void cleanup(){
        for(long id:supportTickets)db.update("delete from support_messages where id=?",id);
        for(int id:created)users.findById(id).ifPresent(accounts::delete);
    }
    private UserAccount player(){String k="be87http_"+UUID.randomUUID().toString().replace("-","");var u=auth.register(k+"@example.org",k,"Test","Player",PASSWORD);created.add(u.getId());return u;}
    private UserAccount fresh(Integer id){return users.findById(id).orElseThrow();}
    private int role(String name){return roles.findByNameIgnoreCase(name).orElseThrow().getId();}
    private record Handshake(MockHttpSession session,String csrf) {}
    private record Login(MvcResult result,MockHttpSession session,String bearer) {}
    private Handshake csrf(MockHttpSession session,String value) throws Exception {
        var req=get("/api/auth/csrf");if(session!=null)req.session(session);if(value!=null)req.cookie(cookie(value));
        var r=mvc.perform(req).andExpect(status().isOk()).andReturn();
        return new Handshake((MockHttpSession)r.getRequest().getSession(false),tree(r).path("token").asText());
    }
    private JsonNode tree(MvcResult r)throws Exception{return json.readTree(r.getResponse().getContentAsString());}
    private Cookie cookie(String value){return new Cookie(RememberMeHttp.COOKIE,value);}
    private List<String> headers(MvcResult r){return r.getResponse().getHeaders("Set-Cookie").stream().filter(h->h.startsWith(RememberMeHttp.COOKIE+"=")).toList();}
    private String bearer(MvcResult r){var h=headers(r);if(h.isEmpty())return null;assertEquals(1,h.size());return h.getFirst().split(";",2)[0].substring(RememberMeHttp.COOKIE.length()+1);}
    private UUID device(String bearer){return UUID.fromString(bearer.substring(0,36));}
    private Login login(UserAccount user,String option,MockHttpSession old,String prior,boolean secure)throws Exception{
        var csrf=csrf(old,prior);String before=csrf.session().getId();
        String body="{\"email\":\""+user.getEmail()+"\",\"password\":\""+PASSWORD+"\""+(option==null?"":",\"rememberMe\":"+option)+"}";
        var req=post("/api/auth/login").session(csrf.session()).secure(secure).header("X-CSRF-TOKEN",csrf.csrf()).contentType("application/json").content(body);
        if(prior!=null)req.cookie(cookie(prior));
        var result=mvc.perform(req).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(user.getId())).andReturn();
        var session=(MockHttpSession)result.getRequest().getSession(false);assertNotEquals(before,session.getId());
        return new Login(result,session,bearer(result));
    }
    private Login remembered(UserAccount user)throws Exception{return login(user,"true",null,null,false);}
    private MvcResult me(String value,MockHttpSession session,int expected)throws Exception {
        var req=get("/api/auth/me");if(value!=null)req.cookie(cookie(value));if(session!=null)req.session(session);
        return mvc.perform(req).andExpect(status().is(expected)).andReturn();
    }
    private void cleared(MvcResult result){assertEquals("",bearer(result));assertTrue(headers(result).getFirst().contains("Max-Age=0"));assertTrue(headers(result).getFirst().contains("Path=/api"));}
    @Test void defaultFalseAndExplicitFalseKeepOrdinarySession()throws Exception{
        var u=player();for(String option:Arrays.asList(null,"false","null")){
            var l=login(u,option,null,null,false);assertNull(l.bearer());assertNull(l.session().getAttribute(RememberMeHttp.DEVICE));
            assertEquals(1800,l.session().getMaxInactiveInterval());assertEquals(u.getId().intValue(),tree(me(null,l.session(),200)).path("id").asInt());
        }assertEquals(0,tokens.countByUserId(u.getId()));
    }
    @Test void optedInCookieHasCorrectFlagsAndNoCredentialInJson()throws Exception{
        var u=player();var l=remembered(u);assertNotNull(l.bearer());var h=headers(l.result()).getFirst();
        assertTrue(h.contains("HttpOnly"));assertTrue(h.contains("SameSite=Lax"));assertTrue(h.contains("Path=/api"));assertFalse(h.contains("Domain="));assertFalse(h.contains("; Secure"));
        var age=java.util.regex.Pattern.compile("Max-Age=(\\d+)").matcher(h);assertTrue(age.find());long seconds=Long.parseLong(age.group(1));assertTrue(seconds<=2592000&&seconds>=2591990);
        assertEquals(device(l.bearer()),l.session().getAttribute(RememberMeHttp.DEVICE));assertEquals(1800,l.session().getMaxInactiveInterval());
        assertFalse(l.result().getResponse().getContentAsString().contains(l.bearer()));assertEquals(1,tokens.countByUserId(u.getId()));
    }
    @Test void secureRequestSetsSecureCookie()throws Exception{
        var l=login(player(),"true",null,null,true);assertTrue(headers(l.result()).getFirst().contains("; Secure"));
    }
    @Test void staffCannotOptInAndRegistrationDoesNotRemember()throws Exception{
        var u=player();u.setRoleId(role("ADMIN"));u=users.saveAndFlush(u);var staff=remembered(u);assertNull(staff.bearer());assertEquals(0,tokens.countByUserId(u.getId()));
        var c=csrf(null,null);String k="be87reg_"+UUID.randomUUID().toString().replace("-","");
        var r=mvc.perform(post("/api/auth/register").session(c.session()).header("X-CSRF-TOKEN",c.csrf()).contentType("application/json")
            .content("{\"email\":\""+k+"@example.org\",\"displayName\":\""+k+"\",\"password\":\""+PASSWORD+"\"}"))
            .andExpect(status().isOk()).andReturn();int id=tree(r).path("id").asInt();created.add(id);assertNull(bearer(r));assertEquals(0,tokens.countByUserId(id));
    }
    @Test void invalidRememberMeAndFailedPasswordDoNotReplaceCookie()throws Exception{
        var u=player();var l=remembered(u);var c=csrf(l.session(),l.bearer());
        var invalid=mvc.perform(post("/api/auth/login").session(c.session()).cookie(cookie(l.bearer())).header("X-CSRF-TOKEN",c.csrf()).contentType("application/json")
            .content("{\"email\":\""+u.getEmail()+"\",\"password\":\""+PASSWORD+"\",\"rememberMe\":\"true\"}"))
            .andExpect(status().isBadRequest()).andReturn();assertNull(bearer(invalid));
        var failed=mvc.perform(post("/api/auth/login").session(c.session()).cookie(cookie(l.bearer())).header("X-CSRF-TOKEN",c.csrf()).contentType("application/json")
            .content("{\"email\":\""+u.getEmail()+"\",\"password\":\"wrong\",\"rememberMe\":true}"))
            .andExpect(status().isUnauthorized()).andReturn();assertNull(bearer(failed));assertTrue(remember.deviceActive(fresh(u.getId()),device(l.bearer())));
    }
    @Test void restoresWithoutSessionRotatesOnceAndRecordsPresence()throws Exception{
        var u=player();var l=remembered(u);l.session().invalidate();
        var restored=me(l.bearer(),null,200);assertEquals(u.getId().intValue(),tree(restored).path("id").asInt());
        String successor=bearer(restored);assertNotNull(successor);assertNotEquals(l.bearer(),successor);assertEquals(device(l.bearer()),device(successor));
        var session=(MockHttpSession)restored.getRequest().getSession(false);assertEquals(1800,session.getMaxInactiveInterval());
        assertEquals(device(successor),session.getAttribute(RememberMeHttp.DEVICE));assertNull(bearer(me(successor,session,200)));
        assertTrue(identity.onlinePlayerIds(List.of(fresh(u.getId()))).contains(u.getId()));
        mvc.perform(get("/api/profile").session(session)).andExpect(status().isOk());
    }
    @Test void publicRequestsAndCsrfHandshakeDoNotRestoreOrRotate()throws Exception{
        var l=remembered(player());for(String path:List.of("/api/cards","/api/packs","/api/public/maintenance")){
            var r=mvc.perform(get(path).cookie(cookie(l.bearer()))).andExpect(status().isOk()).andReturn();assertNull(bearer(r));
        }
        var c=csrf(null,l.bearer());assertNull(c.session().getAttribute(SessionIdentityService.KEY));String before=c.session().getId();
        var r=me(l.bearer(),c.session(),200);assertNotNull(bearer(r));assertNotEquals(before,r.getRequest().getSession(false).getId());
    }
    @Test void invalidExpiredAndDuplicateCookiesNeverClearNewerBrowserCookie()throws Exception{
        var l=remembered(player());assertNull(bearer(me("invalid",null,401)));
        var wrong=device(l.bearer())+"."+"A".repeat(43);assertNull(bearer(me(wrong,null,401)));
        var duplicate=mvc.perform(get("/api/auth/me").cookie(cookie(l.bearer()),cookie(wrong))).andExpect(status().isUnauthorized()).andReturn();assertNull(bearer(duplicate));
        db.update("update remember_me_tokens set expires_at=? where id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(1)),device(l.bearer()));
        assertNull(bearer(me(l.bearer(),null,401)));
    }
    @Test void csrfMissingBlocksMutationBeforeRememberRestoreAndRealTokenAllowsIt()throws Exception{
        var u=player();var l=remembered(u);var path="/api/profile";String body="{\"name\":\"Restored\"}";
        var denied=mvc.perform(patch(path).cookie(cookie(l.bearer())).contentType("application/json").content(body)).andExpect(status().isForbidden()).andReturn();assertNull(bearer(denied));
        var c=csrf(null,l.bearer());var allowed=mvc.perform(patch(path).session(c.session()).cookie(cookie(l.bearer())).header("X-CSRF-TOKEN",c.csrf()).contentType("application/json").content(body))
            .andExpect(status().isOk()).andReturn();assertNotNull(bearer(allowed));assertEquals("Restored",fresh(u.getId()).getName());
        var next=csrf((MockHttpSession)allowed.getRequest().getSession(false),bearer(allowed));assertNotNull(next.csrf());
    }
    @Test void logoutRevokesSessionDeviceEvenWithoutCookieAndPreservesOtherDevices()throws Exception{
        var u=player();var a=remembered(u);var b=remembered(u);var c=csrf(a.session(),null);
        var r=mvc.perform(post("/api/auth/logout").session(c.session()).header("X-CSRF-TOKEN",c.csrf())).andExpect(status().isNoContent()).andReturn();cleared(r);
        assertNull(bearer(me(a.bearer(),null,401)));assertTrue(remember.deviceActive(fresh(u.getId()),device(b.bearer())));assertEquals(200,me(b.bearer(),b.session(),200).getResponse().getStatus());
    }
    @Test void cookieOnlyLogoutRequiresCsrfAndNeverRestores()throws Exception{
        var u=player();var l=remembered(u);var denied=mvc.perform(post("/api/auth/logout").cookie(cookie(l.bearer()))).andExpect(status().isForbidden()).andReturn();assertNull(bearer(denied));
        var c=csrf(null,l.bearer());var r=mvc.perform(post("/api/auth/logout").session(c.session()).cookie(cookie(l.bearer())).header("X-CSRF-TOKEN",c.csrf())).andExpect(status().isNoContent()).andReturn();cleared(r);
        assertEquals(0,tokens.countByUserId(u.getId()));assertNull(bearer(me(l.bearer(),null,401)));
    }
    @Test void optingOutRevokesPreviousDeviceAndLeavesOrdinarySession()throws Exception{
        var u=player();var a=remembered(u);var b=remembered(u);var normal=login(u,"false",a.session(),a.bearer(),false);cleared(normal.result());
        assertNull(normal.session().getAttribute(RememberMeHttp.DEVICE));assertEquals(1,tokens.countByUserId(u.getId()));
        assertNull(bearer(me(a.bearer(),null,401)));assertTrue(remember.deviceActive(fresh(u.getId()),device(b.bearer())));me(null,normal.session(),200);
    }
    @Test void expiredOrRevokedDeviceInvalidatesLiveSessionAndPresence()throws Exception{
        var u=player();var a=remembered(u);db.update("update remember_me_tokens set expires_at=? where id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(1)),device(a.bearer()));
        assertFalse(identity.onlinePlayerIds(List.of(fresh(u.getId()))).contains(u.getId()));assertNull(bearer(me(a.bearer(),a.session(),401)));
        var b=remembered(u);remember.revokeDevice(u.getId(),device(b.bearer()));assertFalse(identity.onlinePlayerIds(List.of(fresh(u.getId()))).contains(u.getId()));assertNull(bearer(me(b.bearer(),b.session(),401)));
    }
    @Test void passwordChangeClearsCookieAndKeepsOnlyRefreshedOrdinarySession()throws Exception{
        var u=player();var a=remembered(u);var b=remembered(u);var c=csrf(a.session(),a.bearer());
        var r=mvc.perform(put("/api/profile/password").session(c.session()).cookie(cookie(a.bearer())).header("X-CSRF-TOKEN",c.csrf()).contentType("application/json")
            .content("{\"currentPassword\":\""+PASSWORD+"\",\"newPassword\":\"NewLocalPassword456!\"}"))
            .andExpect(status().isNoContent()).andReturn();cleared(r);assertEquals(0,tokens.countByUserId(u.getId()));
        var session=(MockHttpSession)r.getRequest().getSession(false);assertNull(session.getAttribute(RememberMeHttp.DEVICE));me(null,session,200);me(b.bearer(),b.session(),401);
    }
    @Test void resetRoleDeactivationAndErasurePreventRestoration()throws Exception{
        var u=player();var a=remembered(u);var delivery=resets.issue(u.getEmail()).orElseThrow();resets.reset(delivery.token(),"ResetLocalPassword789!");me(a.bearer(),null,401);
        var admin=player();admin.setRoleId(role("ADMIN"));admin=users.saveAndFlush(admin);var b=player();var l=remembered(b);
        management.role(admin.getId(),b.getId(),Map.of("roleId",role("DEVELOPER")));management.role(admin.getId(),b.getId(),Map.of("roleId",role("USER")));me(l.bearer(),null,401);
        var next=remembered(fresh(b.getId()));management.accountState(admin.getId(),b.getId(),Map.of("active",false));management.accountState(admin.getId(),b.getId(),Map.of("active",true));me(next.bearer(),null,401);
        var last=remembered(fresh(b.getId()));accounts.delete(fresh(b.getId()));me(last.bearer(),null,401);
    }
    @Test void concurrentRestoresReturnOneReplacementAndNoClearingHeader()throws Exception{
        var u=player();var l=remembered(u);u=fresh(u.getId());u.setLastLoginAt(ZonedDateTime.now(EconomyService.ROMA).minusDays(1).toInstant());users.saveAndFlush(u);
        CountDownLatch ready=new CountDownLatch(2),start=new CountDownLatch(1);
        try(var executor=Executors.newFixedThreadPool(2)){
            Callable<MvcResult> action=()->{ready.countDown();if(!start.await(10,TimeUnit.SECONDS))throw new TimeoutException();return me(l.bearer(),null,200);};
            var a=executor.submit(action);var b=executor.submit(action);
            try{assertTrue(ready.await(10,TimeUnit.SECONDS));start.countDown();var results=List.of(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS));
                var replacements=results.stream().map(this::bearer).filter(Objects::nonNull).toList();assertEquals(1,replacements.size());assertFalse(replacements.getFirst().isEmpty());
                assertEquals(device(l.bearer()),device(replacements.getFirst()));for(var r:results)assertEquals(l.session().getAttribute(SessionIdentityService.KEY),tree(r).path("id").asInt());
            }finally{start.countDown();a.cancel(true);b.cancel(true);executor.shutdownNow();}
        }var after=fresh(u.getId());assertEquals(3,after.getCreditBalance());assertEquals(2,after.getDailyStreak());
    }
    @Test void staleAuthenticatedSessionNeverSwitchesToAnotherCookieIdentity()throws Exception{
        var a=remembered(player());var b=remembered(player());Integer id=(Integer)a.session().getAttribute(SessionIdentityService.KEY);remember.revokeDevice(id,device(a.bearer()));
        assertNull(bearer(me(b.bearer(),a.session(),401)));me(b.bearer(),null,200);
    }
    @Test void swaggerDocumentsOptionalBooleanAndLogoutCsrf()throws Exception{
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath("$.components.schemas.LoginRequest.properties.rememberMe.type").value("boolean"))
            .andExpect(jsonPath("$.paths['/api/auth/logout'].post.responses['403']").exists());
    }

    private static final String SUPPORT="/api/support/messages";
    private Map<String,String> supportBody(boolean guestFields){
        var body=new HashMap<>(Map.of("type","SUPPORT","subject","Synthetic support "+UUID.randomUUID(),"message","Synthetic support message for HTTP regression."));
        if(guestFields){body.put("name","Guest Fixture");body.put("email","guest-"+UUID.randomUUID()+"@example.org");}
        return body;
    }
    private ResultActions sendSupport(Handshake c,Map<String,String> body,String... cookies)throws Exception{
        var req=post(SUPPORT).session(c.session()).header("X-CSRF-TOKEN",c.csrf()).contentType("application/json").content(json.writeValueAsString(body));
        if(cookies.length>0)req.cookie(Arrays.stream(cookies).map(this::cookie).toArray(Cookie[]::new));
        return mvc.perform(req);
    }
    private long supportId(MvcResult r)throws Exception{
        long id=tree(r).path("ticketId").asLong();assertTrue(id>0);supportTickets.add(id);return id;
    }
    private void assertSupportOwner(long ticket,UserAccount user){
        var row=db.queryForMap("select user_id,name,email from support_messages where id=?",ticket);
        assertEquals(user.getId(),row.get("user_id"));assertEquals(user.getUsername(),row.get("name"));assertEquals(user.getEmail(),row.get("email"));
    }
    private void assertAnonymousSupport(long ticket,Map<String,String> body){
        var row=db.queryForMap("select user_id,name,email from support_messages where id=?",ticket);
        assertNull(row.get("user_id"));assertEquals(body.get("name"),row.get("name"));assertEquals(body.get("email"),row.get("email"));
    }
    @Test void rememberedSupportWithoutContactFieldsRestoresIdentity()throws Exception{
        var u=player();var l=remembered(u);l.session().invalidate();var c=csrf(null,l.bearer());
        assertNull(c.session().getAttribute(SessionIdentityService.KEY));
        var r=sendSupport(c,supportBody(false),l.bearer()).andExpect(status().isOk()).andReturn();
        long id=supportId(r);assertSupportOwner(id,u);assertNotNull(bearer(r));assertNotEquals(l.bearer(),bearer(r));
        assertEquals(u.getId(),r.getRequest().getSession(false).getAttribute(SessionIdentityService.KEY));
        assertEquals("no-store",r.getResponse().getHeader("Cache-Control"));
        mvc.perform(get(SUPPORT).session((MockHttpSession)r.getRequest().getSession(false))).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
    }
    @Test void rememberedSupportIgnoresSuppliedGuestIdentity()throws Exception{
        var u=player();var l=remembered(u);l.session().invalidate();
        var r=sendSupport(csrf(null,l.bearer()),supportBody(true),l.bearer()).andExpect(status().isOk()).andReturn();
        assertSupportOwner(supportId(r),u);
    }
    @Test void ordinaryAndPreviouslyRestoredSessionsStillOwnSupportTickets()throws Exception{
        var u=player();var ordinary=login(u,"false",null,null,false);
        assertSupportOwner(supportId(sendSupport(csrf(ordinary.session(),null),supportBody(false)).andExpect(status().isOk()).andReturn()),u);
        var l=remembered(u);l.session().invalidate();var restored=me(l.bearer(),null,200);
        var c=csrf((MockHttpSession)restored.getRequest().getSession(false),bearer(restored));
        assertSupportOwner(supportId(sendSupport(c,supportBody(false),bearer(restored)).andExpect(status().isOk()).andReturn()),u);
    }
    @Test void guestSupportStillAllowsAnonymousContact()throws Exception{
        var c=csrf(null,null);var body=supportBody(true);
        var r=sendSupport(c,body).andExpect(status().isOk()).andReturn();assertAnonymousSupport(supportId(r),body);
        assertNull(c.session().getAttribute(SessionIdentityService.KEY));
        sendSupport(csrf(null,null),supportBody(false)).andExpect(status().isBadRequest());
    }
    @Test void revokedExpiredMalformedAndDuplicateCookiesCannotClaimSupportIdentity()throws Exception{
        var u=player();var revoked=remembered(u);remember.revokeCookie(revoked.bearer());
        var expired=remembered(u);db.update("update remember_me_tokens set expires_at=? where id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(1)),device(expired.bearer()));
        var valid=remembered(u);
        for(String[] credentials:List.of(new String[]{revoked.bearer()},new String[]{expired.bearer()},new String[]{"invalid"},new String[]{valid.bearer(),"invalid"})){
            var c=csrf(null,null);var body=supportBody(true);var r=sendSupport(c,body,credentials).andExpect(status().isOk()).andReturn();
            assertAnonymousSupport(supportId(r),body);assertNull(c.session().getAttribute(SessionIdentityService.KEY));assertNull(bearer(r));
        }
        assertTrue(remember.deviceActive(fresh(u.getId()),device(valid.bearer())));
    }
    @Test void staleAuthenticatedSessionCannotFallBackToGuestOrAnotherRememberedUser()throws Exception{
        var u=player();var l=login(u,"false",null,null,false);var other=remembered(player());var c=csrf(l.session(),null);
        c.session().setAttribute(SessionIdentityService.STAMP,"revoked-stamp");
        long count=db.queryForObject("select count(*) from support_messages",Long.class);
        var r=sendSupport(c,supportBody(true),other.bearer()).andExpect(status().isUnauthorized()).andReturn();
        assertNull(bearer(r));assertEquals(count,db.queryForObject("select count(*) from support_messages",Long.class).longValue());
    }
    @Test void rememberedSupportDoesNotRestoreWithoutCsrf()throws Exception{
        var u=player();var l=remembered(u);l.session().invalidate();var c=csrf(null,l.bearer());
        long count=db.queryForObject("select count(*) from support_messages",Long.class);
        var r=mvc.perform(post(SUPPORT).session(c.session()).cookie(cookie(l.bearer())).contentType("application/json").content(json.writeValueAsString(supportBody(false))))
            .andExpect(status().isForbidden()).andReturn();
        assertNull(bearer(r));assertNull(c.session().getAttribute(SessionIdentityService.KEY));assertEquals(count,db.queryForObject("select count(*) from support_messages",Long.class).longValue());
    }
    @Test void restoredSupportTicketRemainsPrivateToOwner()throws Exception{
        var u=player();var l=remembered(u);l.session().invalidate();
        long id=supportId(sendSupport(csrf(null,l.bearer()),supportBody(false),l.bearer()).andExpect(status().isOk()).andReturn());
        var other=login(player(),"false",null,null,false);
        mvc.perform(get(SUPPORT+"/"+id+"/replies").session(other.session())).andExpect(status().isForbidden());
        mvc.perform(get(SUPPORT).session(other.session())).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }
}
