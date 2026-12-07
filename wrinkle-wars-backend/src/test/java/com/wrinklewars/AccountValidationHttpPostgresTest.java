package com.wrinklewars;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.AuthService;
import com.wrinklewars.services.PasswordResetService;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Tests account field limits and BCrypt byte boundaries without altering existing resources. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class AccountValidationHttpPostgresTest {
    private static final String OLD="LocalTest123!";
    private static final String BYTE72="\u00e9".repeat(36);
    private static final String BYTE73=BYTE72+"a";
    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper json;
    @Autowired AuthService auth;
    @Autowired PasswordResetService resets;
    @Autowired PasswordEncoder encoder;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired CardInstanceRepository cards;
    @Autowired DeckRepository decks;
    @Autowired PackPurchaseRepository packs;
    @Autowired CreditTransactionRepository credits;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private String key(){return "be96_"+UUID.randomUUID().toString().replace("-","");}
    private String mail(String key,int size){
        int remaining=size-key.length()-1-4;
        return key+"@"+"a.".repeat(remaining/2)+(remaining%2==1?"a":"")+"test";
    }
    private Map<String,String> registration(){String k=key();return new HashMap<>(Map.of("email",k+"@example.org","displayName",k,"password",OLD));}
    private ResultActions register(Map<String,String> data)throws Exception{return mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(json.writeValueAsString(data)));}
    private void bad(ResultActions result)throws Exception{result.andExpect(status().isBadRequest()).andExpect(content().contentTypeCompatibleWith("application/problem+json")).andExpect(jsonPath("$.status").value(400));}
    private void rejected(Map<String,String> data)throws Exception{
        long u=users.count(),c=cards.count(),d=decks.count(),p=packs.count(),t=credits.count();
        bad(register(data));
        assertEquals(u,users.count());assertEquals(c,cards.count());assertEquals(d,decks.count());assertEquals(p,packs.count());assertEquals(t,credits.count());
        assertFalse(users.existsByUsernameIgnoreCase(data.get("displayName")));
    }
    private UserAccount player(){String k=key();return auth.register(k+"@example.org",k,"Test","Player",OLD);}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private UserAccount staff(){var u=player();u.setRoleId(roles.findByNameIgnoreCase("ADMIN").orElseThrow().getId());u.setStaffSetupRequired(true);return users.saveAndFlush(u);}
    private ResultActions change(UserAccount u,String password)throws Exception{return mvc.perform(put("/api/profile/password").session(session(u)).with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("currentPassword",OLD,"newPassword",password))));}
    private ResultActions activate(UserAccount u,String email,String password)throws Exception{return mvc.perform(post("/api/auth/staff/activate").session(session(u)).with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("name","Test","surname","Staff","email",email,"currentPassword",OLD,"newPassword",password))));}
    @Test void registrationAcceptsExactLimits()throws Exception{
        var data=registration();data.put("email",mail(data.get("displayName"),254));data.put("name","N".repeat(80));data.put("surname","S".repeat(80));data.put("password",BYTE72);
        register(data).andExpect(status().isOk());var u=users.findByEmailIgnoreCase(data.get("email")).orElseThrow();
        assertEquals(80,u.getName().length());assertEquals(80,u.getSurname().length());assertTrue(encoder.matches(BYTE72,u.getPasswordHash()));
        assertEquals(15,cards.findByUserId(u.getId()).size());assertEquals(1,decks.countByUserId(u.getId()));assertEquals(3,packs.findByUserIdOrderByPurchasedAtDesc(u.getId()).size());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andExpect(jsonPath("$.components.schemas.RegistrationRequest.properties.email.maxLength").value(254))
            .andExpect(jsonPath("$.components.schemas.RegistrationRequest.properties.name.maxLength").value(80))
            .andExpect(jsonPath("$.components.schemas.RegistrationRequest.properties.surname.maxLength").value(80))
            .andExpect(jsonPath("$.components.schemas.RegistrationRequest.properties.password.description",org.hamcrest.Matchers.containsString("72 UTF-8 bytes")));
    }
    @Test void optionalNamesRemainOptional()throws Exception{
        var data=registration();register(data).andExpect(status().isOk());var u=users.findByEmailIgnoreCase(data.get("email")).orElseThrow();assertNull(u.getName());assertNull(u.getSurname());
    }
    @Test void registrationRejectsLongName()throws Exception{var data=registration();data.put("name","N".repeat(81));rejected(data);}
    @Test void registrationRejectsLongSurname()throws Exception{var data=registration();data.put("surname","S".repeat(81));rejected(data);}
    @Test void registrationRejectsLongEmail()throws Exception{var data=registration();data.put("email",mail(data.get("displayName"),255));rejected(data);}
    @Test void registrationRejectsOverlongUtf8Password()throws Exception{var data=registration();data.put("password",BYTE73);rejected(data);}
    @Test void directRegistrationAlsoRejectsLongFields(){
        String k=key();var ex=assertThrows(ResponseStatusException.class,()->auth.register(k+"@example.org",k,"N".repeat(81),null,OLD));assertEquals(HttpStatus.BAD_REQUEST,ex.getStatusCode());assertFalse(users.existsByUsernameIgnoreCase(k));
    }
    @Test void profileRejectsLongEmail()throws Exception{
        var u=player();String before=u.getEmail();bad(mvc.perform(patch("/api/profile").session(session(u)).with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("email",mail(key(),255))))));assertEquals(before,u.getEmail());
    }
    @Test void passwordChangeRejectsOverlongUtf8()throws Exception{var u=player();String before=u.getPasswordHash();bad(change(u,BYTE73));assertEquals(before,u.getPasswordHash());}
    @Test void passwordChangeAcceptsExactUtf8Limit()throws Exception{var u=player();change(u,BYTE72).andExpect(status().isNoContent());assertTrue(encoder.matches(BYTE72,users.findById(u.getId()).orElseThrow().getPasswordHash()));}
    @Test void staffRejectsOverlongUtf8()throws Exception{var u=staff();String before=u.getPasswordHash();bad(activate(u,key()+"@example.org","Ab1"+"\u00e9".repeat(35)));assertTrue(u.isStaffSetupRequired());assertEquals(before,u.getPasswordHash());}
    @Test void staffRejectsLongEmail()throws Exception{var u=staff();bad(activate(u,mail(key(),255),"NewStaff123!"));assertTrue(u.isStaffSetupRequired());}
    @Test void staffAcceptsExactUtf8Limit()throws Exception{var u=staff();String p="Ab12"+"\u00e9".repeat(34);activate(u,key()+"@example.org",p).andExpect(status().isOk());assertFalse(u.isStaffSetupRequired());assertTrue(encoder.matches(p,u.getPasswordHash()));}
    @Test void resetRejectsOverlongUtf8WithoutConsumingToken()throws Exception{
        var u=player();String token=resets.issue(u.getEmail()).orElseThrow().token();String before=u.getPasswordHash();
        bad(mvc.perform(post("/api/auth/reset-password").with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("token",token,"newPassword",BYTE73)))));assertEquals(before,u.getPasswordHash());
        resets.reset(token,BYTE72);assertTrue(encoder.matches(BYTE72,users.findById(u.getId()).orElseThrow().getPasswordHash()));
    }
}
