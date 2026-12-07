package com.wrinklewars;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.security.RememberMeHttp;
import com.wrinklewars.services.RememberMeService;
import jakarta.servlet.http.Cookie;
import com.wrinklewars.services.AccountService;
import com.wrinklewars.services.AuthService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Committed PostgreSQL avatar HTTP tests using generated images and synthetic accounts. */
@SpringBootTest @ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class AvatarHttpPostgresTest {
    private static final String OWN="/api/profile/avatar";
    @Autowired AuthService auth;
    @Autowired RememberMeService remember;
    @Autowired AccountService accounts;
    @Autowired UserAccountRepository users;
    @Autowired ObjectMapper json;
    @Autowired WebApplicationContext context;
    private MockMvc mvc;
    private final List<Integer> created=new ArrayList<>();
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    @AfterEach void cleanup(){for(int id:created)users.findById(id).ifPresent(accounts::delete);}
    private UserAccount player(){String key="be86_"+UUID.randomUUID().toString().replace("-","");var u=auth.register(key+"@example.org",key,"Test","Player","LocalTest123!");created.add(u.getId());return u;}
    private UserAccount fresh(UserAccount u){return users.findById(u.getId()).orElseThrow();}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private String url(UserAccount u){return "/api/users/"+u.getId()+"/avatar";}
    private byte[] image(String format,int w,int h,int color)throws Exception{
        var img=new BufferedImage(w,h,format.equals("jpeg")?BufferedImage.TYPE_INT_RGB:BufferedImage.TYPE_INT_ARGB);
        var g=img.createGraphics();try{g.setColor(new java.awt.Color(color,true));g.fillRect(0,0,w,h);}finally{g.dispose();}
        var out=new ByteArrayOutputStream();assertTrue(ImageIO.write(img,format,out));img.flush();return out.toByteArray();
    }
    private byte[] png()throws Exception{return image("png",32,24,0xff336699);}
    private MockMultipartFile file(String type,byte[] bytes){return new MockMultipartFile("avatar","fixture.dat",type,bytes);}
    private ResultActions upload(MockHttpSession s,String type,byte[] bytes)throws Exception{return mvc.perform(multipart(OWN).file(file(type,bytes)).session(s).with(csrf()));}
    private Instant putAvatar(UserAccount u)throws Exception{return putAvatar(u,"image/png",png());}
    private Instant putAvatar(UserAccount u,String type,byte[] bytes)throws Exception{
        var result=upload(session(u),type,bytes).andExpect(status().isOk()).andExpect(jsonPath("$",aMapWithSize(1))).andReturn();
        Instant timestamp=Instant.parse(json.readTree(result.getResponse().getContentAsString()).path("avatarUpdatedAt").asText());assertEquals(timestamp,fresh(u).getAvatarUpdatedAt());return timestamp;
    }
    private MvcResult read(String path,MockHttpSession s)throws Exception{
        return mvc.perform(get(path).session(s)).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("image/png"))
            .andExpect(header().string("Cache-Control",containsString("private"))).andExpect(header().string("Cache-Control",containsString("no-cache")))
            .andExpect(header().string("Vary",containsString("Cookie"))).andExpect(header().string("X-Content-Type-Options","nosniff")).andReturn();
    }
    private String tag(MvcResult r){String value=r.getResponse().getHeader("ETag");assertNotNull(value);assertTrue(value.matches("\"[0-9a-f]{64}\""));return value;}
    private void unavailable(String path,MockHttpSession s,String etag,int statusCode)throws Exception{
        mvc.perform(get(path).session(s).header("If-None-Match",etag)).andExpect(status().is(statusCode)).andExpect(header().doesNotExist("ETag"));
    }
    @Test void missingAvatarAndUnknownTargetReturn404EvenWithWildcard()throws Exception{
        var a=player();var b=player();unavailable(OWN,session(a),"*",404);unavailable(url(b),session(a),"*",404);unavailable("/api/users/2147483647/avatar",session(a),"*",404);
    }
    @Test void anonymousRequestsCannotUseConditionalRead()throws Exception{
        var a=player();putAvatar(a);String etag=tag(read(OWN,session(a)));
        for(String path:List.of(OWN,url(a)))mvc.perform(get(path).header("If-None-Match",etag)).andExpect(status().isUnauthorized()).andExpect(header().doesNotExist("ETag"));
    }
    @Test void ownAndOtherReadSamePrivateRaster()throws Exception{
        var a=player();var b=player();putAvatar(a);var own=read(OWN,session(a));var other=read(url(a),session(b));
        assertEquals(tag(own),tag(other));assertArrayEquals(own.getResponse().getContentAsByteArray(),other.getResponse().getContentAsByteArray());
        assertArrayEquals(fresh(a).getAvatarData(),other.getResponse().getContentAsByteArray());assertEquals(tag(own),tag(read(url(a),session(a))));
    }
    @Test void weakAndListValidatorsReturn304OnlyForExistingVisibleAvatar()throws Exception{
        var a=player();var b=player();putAvatar(a);String etag=tag(read(OWN,session(a)));
        for(String path:List.of(OWN,url(a))){var s=path.equals(OWN)?session(a):session(b);mvc.perform(get(path).session(s).header("If-None-Match","\"different\", W/"+etag))
            .andExpect(status().isNotModified()).andExpect(content().string("")).andExpect(header().string("ETag",etag)).andExpect(header().string("Cache-Control",containsString("private"))).andExpect(header().string("Cache-Control",containsString("no-cache")));}
    }
    @Test void jpegUploadResizesAndReencodesToPng()throws Exception{
        var a=player();putAvatar(a,"image/jpeg",image("jpeg",1024,256,0xffad4400));var result=read(OWN,session(a));
        var img=ImageIO.read(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()));assertEquals(512,img.getWidth());assertEquals(128,img.getHeight());assertEquals("image/png",fresh(a).getAvatarType());
    }
    @Test void rejectsEmptyOversizedAndInvalidDimensions()throws Exception{
        var a=player();var s=session(a);for(byte[] bad:List.of(new byte[0],new byte[2_097_153],image("png",8,20,0xff00ff00),image("png",4001,16,0xff00ff00)))upload(s,"image/png",bad).andExpect(status().isBadRequest());
        assertNull(fresh(a).getAvatarData());assertNull(fresh(a).getAvatarUpdatedAt());
    }
    @Test void rejectsUnsupportedMismatchedAndCorruptFormatsWithoutChangingExistingAvatar()throws Exception{
        var a=player();Instant original=putAvatar(a);var s=session(a);String etag=tag(read(OWN,s));
        upload(s,"image/gif",png()).andExpect(status().isUnsupportedMediaType());upload(s,"image/jpeg",png()).andExpect(status().isBadRequest());upload(s,"image/png",new byte[]{1,2,3}).andExpect(status().isBadRequest());
        assertEquals(original,fresh(a).getAvatarUpdatedAt());assertEquals(etag,tag(read(OWN,s)));
    }
    @Test void userSummaryAndProfileExposeOnlyTimestampNotImageBytes()throws Exception{
        var a=player();var b=player();String path="/api/users/"+a.getId();var s=session(b);
        mvc.perform(get(path).session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.avatarUpdatedAt").value(nullValue()));
        Instant changed=putAvatar(a);for(String lookup:List.of(path,"/api/users?nickname="+a.getUsername())){
            var result=mvc.perform(get(lookup).session(s)).andExpect(status().isOk()).andReturn();var root=json.readTree(result.getResponse().getContentAsString());var row=root.isArray()?root.get(0):root;
            assertEquals(3,row.size());assertEquals(a.getId().intValue(),row.path("id").asInt());assertEquals(changed,Instant.parse(row.path("avatarUpdatedAt").asText()));assertFalse(row.has("avatarData"));assertFalse(row.has("avatarType"));}
        var profile=mvc.perform(get("/api/profile").session(session(a))).andExpect(jsonPath("$.avatarData").doesNotExist()).andReturn();
        assertEquals(changed,Instant.parse(json.readTree(profile.getResponse().getContentAsString()).path("avatarUpdatedAt").asText()));
    }
    @Test void replacementAndDeletionInvalidateOldValidatorsAndAdvanceTimestamp()throws Exception{
        var a=player();var b=player();Instant first=putAvatar(a);String old=tag(read(url(a),session(b)));Instant second=putAvatar(a,"image/png",image("png",32,24,0xff882211));assertTrue(second.isAfter(first));
        var result=mvc.perform(get(url(a)).session(session(b)).header("If-None-Match",old)).andExpect(status().isOk()).andReturn();String replacement=tag(result);assertNotEquals(old,replacement);
        mvc.perform(delete(OWN).session(session(a)).with(csrf())).andExpect(status().isNoContent()).andExpect(content().string(""));var removed=fresh(a);assertNull(removed.getAvatarData());assertNull(removed.getAvatarType());assertTrue(removed.getAvatarUpdatedAt().isAfter(second));
        unavailable(url(a),session(b),replacement,404);unavailable(OWN,session(a),replacement,404);var summary=mvc.perform(get("/api/users/"+a.getId()).session(session(b))).andExpect(status().isOk()).andReturn();
        assertEquals(removed.getAvatarUpdatedAt(),Instant.parse(json.readTree(summary.getResponse().getContentAsString()).path("avatarUpdatedAt").asText()));
    }
    @Test void deactivatedTargetNeverReturns304()throws Exception{
        var a=player();var b=player();putAvatar(a);String etag=tag(read(url(a),session(b)));accounts.deactivate(fresh(a));unavailable(url(a),session(b),etag,404);
    }
    @Test void hiddenLegacyDeletedOnboardingAndPhysicallyErasedTargetsNeverReturn304()throws Exception{
        var viewer=player();var a=player();putAvatar(a);String etag=tag(read(url(a),session(viewer)));var changed=fresh(a);changed.setStaffSetupRequired(true);users.saveAndFlush(changed);unavailable(url(a),session(viewer),etag,404);
        changed=fresh(a);changed.setStaffSetupRequired(false);changed.setDeletedAt(Instant.now());users.saveAndFlush(changed);unavailable(url(a),session(viewer),etag,404);accounts.delete(fresh(a));unavailable(url(a),session(viewer),etag,404);
    }
    @Test void inactiveAndStaleRequestersCannotUseCachedAvatar()throws Exception{
        var a=player();var b=player();putAvatar(a);String etag=tag(read(url(a),session(b)));var before=session(b);accounts.deactivate(fresh(b));unavailable(url(a),before,etag,403);
        var c=player();var stale=session(c);var changed=fresh(c);changed.setPasswordHash("changed-fixture-hash");users.saveAndFlush(changed);unavailable(url(a),stale,etag,401);
    }
    @Test void onboardingRequesterAndMissingCsrfCannotAccessOrMutateAvatar()throws Exception{
        var a=player();var b=player();putAvatar(a);String etag=tag(read(url(a),session(b)));var setup=fresh(b);setup.setStaffSetupRequired(true);setup=users.saveAndFlush(setup);unavailable(url(a),session(setup),etag,403);
        mvc.perform(multipart(OWN).file(file("image/png",png())).session(session(a))).andExpect(status().isForbidden());mvc.perform(delete(OWN).session(session(a))).andExpect(status().isForbidden());assertEquals(etag,tag(read(OWN,session(a))));
    }
    @Test void invalidUploadAfterRememberedRestoreDoesNotRollBackTokenRotation()throws Exception{
        var a=player();var b=player();putAvatar(b);var issued=remember.issue(auth.authenticate(a.getEmail(),"LocalTest123!")).orElseThrow();
        var cookie=new Cookie(RememberMeHttp.COOKIE,issued.token());var handshake=mvc.perform(get("/api/auth/csrf").cookie(cookie)).andExpect(status().isOk()).andReturn();
        String csrfToken=json.readTree(handshake.getResponse().getContentAsString()).path("token").asText();
        var session=(MockHttpSession)handshake.getRequest().getSession(false);
        var failure=mvc.perform(multipart(OWN).file(file("image/png",new byte[0])).cookie(cookie).session(session).header("X-CSRF-TOKEN",csrfToken)).andExpect(status().isBadRequest()).andReturn();
        String prefix=RememberMeHttp.COOKIE+"=";String header=failure.getResponse().getHeaders("Set-Cookie").stream().filter(h->h.startsWith(prefix)).findFirst().orElseThrow();
        String successor=header.split(";",2)[0].substring(prefix.length());assertNotEquals(issued.token(),successor);assertFalse(successor.isBlank());
        mvc.perform(get(url(b)).cookie(new Cookie(RememberMeHttp.COOKIE,successor))).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session((MockHttpSession)failure.getRequest().getSession(false))).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(a.getId()));
        assertNull(fresh(a).getAvatarData());
    }
    @Test void swaggerDocumentsBinaryReadsAndErrors()throws Exception{
        var result=mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();var spec=json.readTree(result.getResponse().getContentAsString());
        for(String path:List.of(OWN,"/api/users/{id}/avatar")){var responses=spec.path("paths").path(path).path("get").path("responses");assertEquals("binary",responses.path("200").path("content").path("image/png").path("schema").path("format").asText());for(String code:List.of("304","401","403","404"))assertTrue(responses.has(code));assertFalse(responses.path("304").has("content"));}
        assertTrue(spec.path("components").path("schemas").path("UserSummary").path("properties").has("avatarUpdatedAt"));
    }
}
