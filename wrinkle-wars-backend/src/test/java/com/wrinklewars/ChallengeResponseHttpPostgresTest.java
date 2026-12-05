package com.wrinklewars;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.ChallengeRepository;
import com.wrinklewars.repositories.DeckRepository;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.AuthService;
import com.wrinklewars.services.SocialService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Checks creation and acceptance timestamps in challenge list and detail responses without changing the persisted challenge status. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class ChallengeResponseHttpPostgresTest {
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired SocialService social;
    @Autowired DeckRepository decks;
    @Autowired ChallengeRepository challenges;
    UserAccount player() {
        String key="challenge_date_"+UUID.randomUUID().toString().replace("-", "");
        return auth.register(key+"@example.org",key,"Test","Player","LocalTest123!",true,true,AuthService.PRIVACY_POLICY_VERSION);
    }
    MockHttpSession session(UserAccount u) {
        var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;
    }
    @Test void listAndDetailExposeTimestampsBeforeAndAfterAcceptance() throws Exception {
        UserAccount a=player(), b=player(); Long ad=decks.findByUserIdOrderByUpdatedAtDesc(a.getId()).getFirst().getId();
        Long bd=decks.findByUserIdOrderByUpdatedAtDesc(b.getId()).getFirst().getId();
        var pending=social.sendChallenge(a.getId(),b.getId(),ad);
        var mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        var s=session(a);
        mvc.perform(get("/api/challenges").session(s)).andExpect(status().isOk()).andExpect(jsonPath("$[0].createdAt").exists()).andExpect(jsonPath("$[0].acceptedAt").value(nullValue()));
        mvc.perform(get("/api/challenges/"+pending.id()).session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.createdAt").exists()).andExpect(jsonPath("$.status").value("PENDING"));
        var running=social.acceptChallenge(b.getId(),pending.id(),bd);
        assertNotNull(running.acceptedAt()); assertEquals(pending.createdAt(),running.createdAt());
        assertEquals("PENDING",challenges.findById(pending.id()).orElseThrow().getStatus());
        mvc.perform(get("/api/challenges/"+pending.id()).session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.createdAt").exists()).andExpect(jsonPath("$.acceptedAt").exists()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }
}
