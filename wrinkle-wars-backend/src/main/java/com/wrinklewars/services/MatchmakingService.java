package com.wrinklewars.services;

import com.wrinklewars.dto.ChallengeResponse;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.security.SessionIdentityService;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Select a recipient, then reuse the existing transactional challenge flow. */
@Service
public class MatchmakingService {
    private final UserAccountRepository users;
    private final SessionIdentityService identity;
    private final SocialService social;

    public MatchmakingService(UserAccountRepository users, SessionIdentityService identity, SocialService social) {
        this.users = users;
        this.identity = identity;
        this.social = social;
    }

    /**
     * Selects an eligible opponent using presence and login recency before creating a pending challenge.
     *
     * @param senderId account requesting matchmaking
     * @param deckId selected deck owned by the sender
     * @return the pending challenge, not a started battle
     * @throws ResponseStatusException if no eligible opponent is available or challenge validation fails
     */
    public ChallengeResponse send(Integer senderId, Long deckId) {
        List<UserAccount> candidates = users.findAll().stream()
            .filter(u -> !senderId.equals(u.getId()))
            .filter(u -> u.isActive() && !u.isDeleted() && !u.isStaffSetupRequired() && u.isGameInitialized())
            .toList();
        Set<Integer> online = identity.onlinePlayerIds(candidates);
        UserAccount recipient = candidates.stream()
            .filter(u -> online.contains(u.getId()) || u.getLastLoginAt() != null)
            .min(Comparator.<UserAccount, Boolean>comparing(u -> !online.contains(u.getId()))
                .thenComparing(UserAccount::getLastLoginAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(UserAccount::getId))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Nessun giocatore disponibile per una sfida"));
        // This method never starts a battle: the recipient must accept the pending request.
        // sendChallenge revalidates the accounts, deck and one-pending-request limit under locks.
        return social.sendChallenge(senderId, recipient.getId(), deckId);
    }
}
