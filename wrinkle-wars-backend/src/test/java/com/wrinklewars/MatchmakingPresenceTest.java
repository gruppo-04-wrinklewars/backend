package com.wrinklewars;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.security.SessionIdentityService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** Checks online presence across authenticated sessions, logout and credential changes. */
class MatchmakingPresenceTest {
    private final SessionIdentityService identity = new SessionIdentityService(mock(UserAccountRepository.class));

    private UserAccount player() {
        UserAccount u = new UserAccount("player","player@example.org","test-hash",1);
        u.setId(8); u.setGameInitialized(true); return u;
    }

    private MockHttpServletRequest login(UserAccount user) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(new MockHttpSession());
        SessionIdentityService.bind(request,user);
        identity.recordPresence(request,user);
        return request;
    }

    @Test void recentAuthenticatedSessionIsOnlineUntilLogout() {
        UserAccount u=player();
        MockHttpServletRequest request=login(u);
        assertEquals(Set.of(8),identity.onlinePlayerIds(List.of(u)));
        request.getSession(false).invalidate();
        assertTrue(identity.onlinePlayerIds(List.of(u)).isEmpty());
    }

    @Test void passwordChangeRevokesOldPresence() {
        UserAccount u=player(); login(u);
        u.setPasswordHash("changed-test-hash");
        assertTrue(identity.onlinePlayerIds(List.of(u)).isEmpty());
    }

    @Test void anotherValidSessionRemainsOnlineAfterLogout() {
        UserAccount u=player();
        MockHttpServletRequest first=login(u); login(u);
        first.getSession(false).invalidate();
        assertEquals(Set.of(8),identity.onlinePlayerIds(List.of(u)));
    }

    @Test void unauthenticatedRequestDoesNotCreatePresence() {
        UserAccount u=player();
        MockHttpServletRequest request=new MockHttpServletRequest();
        request.setSession(new MockHttpSession());
        identity.recordPresence(request,u);
        assertTrue(identity.onlinePlayerIds(List.of(u)).isEmpty());
    }
}
