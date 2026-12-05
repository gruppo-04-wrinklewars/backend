package com.wrinklewars;

import com.wrinklewars.dto.ChallengeResponse;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.MatchmakingService;
import com.wrinklewars.services.SocialService;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.anyCollection;

/** Checks eligible opponent selection, online priority, recent activity and stable tie-breaking. */
class MatchmakingServiceTest {
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final SessionIdentityService identity = mock(SessionIdentityService.class);
    private final SocialService social = mock(SocialService.class);
    private final MatchmakingService service = new MatchmakingService(users, identity, social);

    private UserAccount player(int id, Instant lastLogin) {
        UserAccount u = new UserAccount("player"+id,"player"+id+"@example.org","test-hash",1);
        u.setId(id); u.setGameInitialized(true); u.setLastLoginAt(lastLogin);
        return u;
    }

    private void expect(int id, List<UserAccount> accounts, Set<Integer> online) {
        when(users.findAll()).thenReturn(accounts);
        when(identity.onlinePlayerIds(anyCollection())).thenReturn(online);
        ChallengeResponse response = new ChallengeResponse(99L,1,id,42L,"BASE","PENDING",Instant.now().plusSeconds(3600),null,"sender","opponent",Instant.now(),null);
        when(social.sendChallenge(1,id,42L)).thenReturn(response);
        assertSame(response,service.send(1,42L));
        assertEquals("PENDING",response.status());
        verify(social).sendChallenge(1,id,42L);
        verifyNoMoreInteractions(social);
    }

    @Test void onlineFirstEvenIfOfflineLoginIsNewer() {
        Instant now = Instant.now();
        expect(2,List.of(player(1,now),player(2,now.minusSeconds(1000)),player(3,now)),Set.of(1,2));
    }

    @Test void mostRecentOnlineWins() {
        Instant now = Instant.now();
        expect(3,List.of(player(2,now.minusSeconds(60)),player(3,now),player(4,now.plusSeconds(5))),Set.of(2,3));
    }

    @Test void mostRecentOfflineReceivesPendingRequest() {
        Instant now = Instant.now();
        expect(3,List.of(player(2,now.minusSeconds(60)),player(3,now),player(4,null)),Set.of());
    }

    @Test void excludeSelfInactiveDeletedAndUnconfiguredAccounts() {
        Instant now = Instant.now();
        UserAccount inactive = player(2,now); inactive.setActive(false);
        UserAccount deleted = player(3,now); deleted.setDeletedAt(now);
        UserAccount staff = player(4,now); staff.setStaffSetupRequired(true);
        UserAccount uninitialized = player(5,now); uninitialized.setGameInitialized(false);
        expect(6,List.of(player(1,now),inactive,deleted,staff,uninitialized,player(6,now.minusSeconds(600))),Set.of(1,2,3,4,5));
    }

    @Test void tiesUseStablePlayerId() {
        Instant now = Instant.now();
        expect(2,List.of(player(3,now),player(2,now)),Set.of());
    }

    @Test void noEligiblePlayerDoesNotSend() {
        when(users.findAll()).thenReturn(List.of(player(1,Instant.now()),player(2,null)));
        when(identity.onlinePlayerIds(anyCollection())).thenReturn(Set.of());
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.send(1,42L)).getStatusCode());
        verifyNoInteractions(social);
    }
}
