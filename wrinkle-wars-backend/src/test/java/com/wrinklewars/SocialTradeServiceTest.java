package com.wrinklewars;

import com.wrinklewars.dto.TradeResponse;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.GameService;
import com.wrinklewars.services.SocialService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;


/** Checks the one-card-for-one-card negotiation, final approval, ownership transfer, rejection, cancellation and expiration. */
@ExtendWith(MockitoExtension.class)
class SocialTradeServiceTest {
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

    private Trade trade() {
        Trade trade=new Trade(10,20,Instant.now().plusSeconds(3600));
        trade.setId(81L);
        lenient().when(trades.findForUpdate(81L)).thenReturn(Optional.of(trade));
        lenient().when(trades.findById(81L)).thenReturn(Optional.of(trade));
        for(int id : List.of(10,20)) {
            UserAccount user=new UserAccount("player"+id,"player"+id+"@example.test","hash",1);
            user.setId(id);
            lenient().when(users.findById(id)).thenReturn(Optional.of(user));
            lenient().when(users.findForUpdate(id)).thenReturn(Optional.of(user));
        }
        return trade;
    }
    private CardInstance copy(int user,int model,long id,String state) {
        CardInstance c=new CardInstance(user,model);
        c.setId(id);c.setStatus(state);
        return c;
    }
    private AcceptedTradeCard counter() {
        AcceptedTradeCard counter=new AcceptedTradeCard();
        counter.setTradeId(81L);counter.setCardInstanceId(202L);
        return counter;
    }
    private void responseMocks(CardInstance offered,CardInstance returned,boolean withCounter) {
        when(offers.findByTradeId(81L)).thenReturn(List.of(new OfferedTradeCard(81L,101L)));
        when(instances.findById(101L)).thenReturn(Optional.of(offered));
        if(withCounter) {
            when(acceptedCards.findByTradeId(81L)).thenReturn(List.of(counter()));
            when(instances.findById(202L)).thenReturn(Optional.of(returned));
        } else when(acceptedCards.findByTradeId(81L)).thenReturn(List.of());
    }

    @Test void recipientCanCounterOfferWithoutTransferringCards() {
        Trade t=trade();
        CardInstance offered=copy(10,1,101L,"LOCKED_TRADE");
        CardInstance returned=copy(20,2,202L,"AVAILABLE");
        when(instances.findById(202L)).thenReturn(Optional.of(returned));
        when(instances.findByUserId(20)).thenReturn(List.of(returned));
        when(acceptedCards.findByTradeId(81L)).thenReturn(List.of(),List.of(counter()));
        when(offers.findByTradeId(81L)).thenReturn(List.of(new OfferedTradeCard(81L,101L)));
        when(instances.findById(101L)).thenReturn(Optional.of(offered));
        TradeResponse r=service.counterTrade(20,81L,202L);
        assertEquals("COUNTER_OFFERED",r.status());
        assertEquals(2,r.counterOfferedModelId());
        assertEquals("PENDING",t.getStatus());
        assertEquals("LOCKED_TRADE",returned.getStatus());
        assertEquals(10,offered.getUserId());
        assertEquals(20,returned.getUserId());
        verify(acceptedCards).save(any(AcceptedTradeCard.class));
        verifyNoInteractions(transfers);
    }

    @Test void senderCannotCounterOfferOwnTrade() {
        trade();
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.counterTrade(10,81L,202L));
        assertEquals(HttpStatus.FORBIDDEN,error.getStatusCode());
        verifyNoInteractions(acceptedCards,transfers);
    }

    @Test void senderCannotAcceptBeforeCounterOffer() {
        trade();
        when(acceptedCards.findByTradeId(81L)).thenReturn(List.of());
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.acceptTrade(10,81L));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        verifyNoInteractions(transfers);
    }

    @Test void recipientCannotAcceptOwnCounterOffer() {
        trade();
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.acceptTrade(20,81L));
        assertEquals(HttpStatus.FORBIDDEN,error.getStatusCode());
        verifyNoInteractions(instances,transfers);
    }

    @Test void senderAcceptsAndBothCardsChangeOwner() {
        Trade t=trade();
        CardInstance offered=copy(10,1,101L,"LOCKED_TRADE");
        CardInstance returned=copy(20,2,202L,"LOCKED_TRADE");
        responseMocks(offered,returned,true);
        when(instances.findByUserId(10)).thenReturn(List.of(offered));
        when(instances.findByUserId(20)).thenReturn(List.of(returned));
        TradeResponse r=service.acceptTrade(10,81L);
        assertEquals("ACCEPTED",r.status());
        assertEquals("ACCEPTED",t.getStatus());
        assertEquals(20,offered.getUserId());
        assertEquals(10,returned.getUserId());
        assertEquals("AVAILABLE",offered.getStatus());
        assertEquals("AVAILABLE",returned.getStatus());
        assertNotNull(t.getCompletedAt());
        verify(transfers,times(2)).save(any(CardTransfer.class));
    }

    @Test void senderDeclinesCounterOfferAndUnlocksCards() {
        Trade t=trade();
        CardInstance offered=copy(10,1,101L,"LOCKED_TRADE");
        CardInstance returned=copy(20,2,202L,"LOCKED_TRADE");
        responseMocks(offered,returned,true);
        TradeResponse r=service.rejectTrade(10,81L,false);
        assertEquals("DECLINED",r.status());
        assertEquals("DECLINED",t.getStatus());
        assertEquals("AVAILABLE",offered.getStatus());
        assertEquals("AVAILABLE",returned.getStatus());
        assertEquals(10,offered.getUserId());
        assertEquals(20,returned.getUserId());
        verifyNoInteractions(transfers);
    }

    @Test void recipientCannotDeclineAfterCounterOffer() {
        trade();
        when(acceptedCards.findByTradeId(81L)).thenReturn(List.of(counter()));
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.rejectTrade(20,81L,false));
        assertEquals(HttpStatus.FORBIDDEN,error.getStatusCode());
        verifyNoInteractions(transfers);
    }

    @Test void senderCanCancelPendingCounterOffer() {
        Trade t=trade();
        CardInstance offered=copy(10,1,101L,"LOCKED_TRADE");
        CardInstance returned=copy(20,2,202L,"LOCKED_TRADE");
        responseMocks(offered,returned,true);
        assertEquals("CANCELLED",service.rejectTrade(10,81L,true).status());
        assertEquals("CANCELLED",t.getStatus());
        assertEquals("AVAILABLE",offered.getStatus());
        assertEquals("AVAILABLE",returned.getStatus());
    }

    @Test void recipientCanWithdrawCounterOffer() {
        Trade trade=trade();
        CardInstance offered=copy(10,1,101L,"LOCKED_TRADE");
        CardInstance returned=copy(20,2,202L,"LOCKED_TRADE");
        responseMocks(offered,returned,true);
        assertEquals("CANCELLED",service.rejectTrade(20,81L,true).status());
        assertEquals("CANCELLED",trade.getStatus());
        assertEquals("AVAILABLE",offered.getStatus());
        assertEquals("AVAILABLE",returned.getStatus());
        verifyNoInteractions(transfers);
    }

    @Test void expiredTradeCannotBeAccepted() {
        Trade t=trade(); t.setExpiresAt(Instant.now().minusSeconds(1));
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.acceptTrade(10,81L));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        verifyNoInteractions(transfers);
    }
    @Test void recipientCanDeclineBeforeCounterOffer() {
        Trade t=trade();
        CardInstance offered=copy(10,1,101L,"LOCKED_TRADE");
        responseMocks(offered,null,false);
        TradeResponse r=service.rejectTrade(20,81L,false);
        assertEquals("DECLINED",r.status());
        assertEquals("DECLINED",t.getStatus());
        assertEquals("AVAILABLE",offered.getStatus());
        verifyNoInteractions(transfers);
    }

    @Test void secondCounterOfferIsRejected() {
        trade();
        when(acceptedCards.findByTradeId(81L)).thenReturn(List.of(counter()));
        ResponseStatusException error=assertThrows(ResponseStatusException.class,
            () -> service.counterTrade(20,81L,202L));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        verifyNoInteractions(transfers);
    }

    @Test void expirationUnlocksBothCardsWithoutTransfer() {
        Trade t=new Trade(10,20,Instant.now().plusSeconds(3600));
        t.setId(81L);
        t.setExpiresAt(Instant.now().minusSeconds(1));
        when(trades.findAll()).thenReturn(List.of(t));
        when(trades.findForUpdate(81L)).thenReturn(Optional.of(t));
        CardInstance offered=copy(10,1,101L,"LOCKED_TRADE");
        CardInstance returned=copy(20,2,202L,"LOCKED_TRADE");
        when(offers.findByTradeId(81L)).thenReturn(List.of(new OfferedTradeCard(81L,101L)));
        when(acceptedCards.findByTradeId(81L)).thenReturn(List.of(counter()));
        when(instances.findById(101L)).thenReturn(Optional.of(offered));
        when(instances.findById(202L)).thenReturn(Optional.of(returned));
        service.expire();
        assertEquals("EXPIRED",t.getStatus());
        assertEquals("AVAILABLE",offered.getStatus());
        assertEquals("AVAILABLE",returned.getStatus());
        verifyNoInteractions(transfers);
    }

}
