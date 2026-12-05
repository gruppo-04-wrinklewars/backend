package com.wrinklewars;

import com.wrinklewars.dto.ChallengeResponse;
import com.wrinklewars.entities.Challenge;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.GameService;
import com.wrinklewars.services.SocialService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


/** Checks authorization and idempotence when rejecting a challenge without transferring or retaining unnecessary reservations. */
@ExtendWith(MockitoExtension.class)
class SocialChallengeServiceTest {
    @Mock UserAccountRepository users;
    @Mock DeckRepository decks;
    @Mock DeckCompositionRepository compositions;
    @Mock CardInstanceRepository instances;
    @Mock TradeRepository trades;
    @Mock ChallengeRepository challenges;
    @Mock OfferedTradeCardRepository offers;
    @Mock RequestedTradeCardRepository requests;
    @Mock AcceptedTradeCardRepository acceptedCards;
    @Mock CardTransferRepository transfers;
    @Mock GameService gameService;
    @Mock EntityManager em;
    @Mock com.wrinklewars.services.NotificationService notifications;
    @InjectMocks SocialService service;

    private Challenge newChallenge() {
        Challenge challenge=new Challenge(10,20,101L,1,Instant.now().plusSeconds(3600));
        challenge.setId(55L);
        return challenge;
    }

    @Test void recipientCanRejectChallengeWithoutDeck() {
        Challenge challenge=newChallenge();
        when(challenges.findForUpdate(55L)).thenReturn(Optional.of(challenge));
        ChallengeResponse response=service.rejectChallenge(20,55L,false);
        assertEquals("DECLINED",challenge.getStatus());
        assertEquals("DECLINED",response.status());
        verify(challenges).saveAndFlush(challenge);
        verify(gameService).release(challenge);
    }

    @Test void repeatedRejectionIsIdempotent() {
        Challenge challenge=newChallenge(); challenge.setStatus("DECLINED");
        when(challenges.findForUpdate(55L)).thenReturn(Optional.of(challenge));
        assertEquals("DECLINED",service.rejectChallenge(20,55L,false).status());
        verify(challenges,never()).saveAndFlush(any());
        verifyNoInteractions(gameService);
    }

    @Test void senderCannotRejectOnBehalfOfRecipient() {
        Challenge challenge=newChallenge();
        when(challenges.findForUpdate(55L)).thenReturn(Optional.of(challenge));
        ResponseStatusException error=assertThrows(ResponseStatusException.class,
            () -> service.rejectChallenge(10,55L,false));
        assertEquals(HttpStatus.FORBIDDEN,error.getStatusCode());
    }
}
