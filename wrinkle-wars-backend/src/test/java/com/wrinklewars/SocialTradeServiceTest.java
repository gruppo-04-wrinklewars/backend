package com.wrinklewars;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Direct proposal state machine, ownership, terminal actions, legacy safety and reservations. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness=Strictness.LENIENT)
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
    @Mock NotificationService notifications;
    @InjectMocks SocialService service;

    private UserAccount user(int id) {
        UserAccount u=new UserAccount("player"+id,"player"+id+"@example.test","hash",1);u.setId(id);
        when(users.findById(id)).thenReturn(Optional.of(u));when(users.findForUpdate(id)).thenReturn(Optional.of(u));return u;
    }
    private CardInstance copy(int user,int model,long id,String state) {
        CardInstance c=new CardInstance(user,model);c.setId(id);c.setStatus(state);
        when(instances.findById(id)).thenReturn(Optional.of(c));return c;
    }
    private AcceptedTradeCard legacyCounter() {
        AcceptedTradeCard row=new AcceptedTradeCard();row.setTradeId(81L);row.setCardInstanceId(202L);return row;
    }
    private Trade trade() {
        user(10);user(20);Trade t=new Trade(10,20,Instant.now().plusSeconds(3600));t.setId(81L);
        var participants=mock(TradeRepository.Participants.class);
        when(participants.getSenderId()).thenReturn(10);when(participants.getRecipientId()).thenReturn(20);
        when(trades.findParticipants(81L)).thenReturn(Optional.of(participants));when(trades.findForUpdate(81L)).thenReturn(Optional.of(t));
        when(offers.findByTradeId(81L)).thenReturn(List.of(new OfferedTradeCard(81L,101L)));
        when(requests.findByTradeId(81L)).thenReturn(List.of(new RequestedTradeCard(81L,2,(short)1)));
        return t;
    }
    private CardInstance offered(String state) {
        CardInstance c=copy(10,1,101L,state);when(instances.findByUserId(10)).thenReturn(List.of(c));return c;
    }
    private CardInstance requested(String state) {
        CardInstance c=copy(20,2,202L,state);when(instances.findByUserId(20)).thenReturn(List.of(c));return c;
    }
    private void status(HttpStatus expected,org.junit.jupiter.api.function.Executable action) {
        assertEquals(expected,assertThrows(ResponseStatusException.class,action).getStatusCode());
    }
    @Test void completeProposalReservesOnlyOfferedCopy() {
        Trade t=trade();CardInstance a=offered("AVAILABLE"),b=requested("AVAILABLE");
        when(trades.save(any(Trade.class))).thenReturn(t);
        var response=service.sendTrade(10,20,101L,2);
        assertEquals("PENDING",response.status());assertEquals(2,response.requestedCardId());assertEquals(101L,response.offeredCardId());
        assertEquals("LOCKED_TRADE",a.getStatus());assertEquals("AVAILABLE",b.getStatus());
        verify(requests).save(argThat(row->row.getTradeId().equals(81L)&&row.getCardId().equals(2)&&row.getQuantity()==1));
        verify(offers).save(any(OfferedTradeCard.class));verify(instances,never()).save(b);
        verify(notifications).trade(NotificationType.TRADE_RECEIVED,20,10,81L);verifyNoInteractions(transfers);
    }
    @Test void unavailableRequestedModelPreventsProposal() {
        trade();CardInstance a=offered("AVAILABLE");requested("LOCKED_TRADE");
        status(HttpStatus.CONFLICT,()->service.sendTrade(10,20,101L,2));
        assertEquals("AVAILABLE",a.getStatus());verify(trades,never()).save(any());verify(requests,never()).save(any());verifyNoInteractions(transfers,notifications);
    }
    @Test void senderCannotAccept() {
        trade();status(HttpStatus.FORBIDDEN,()->service.acceptTrade(10,81L));verifyNoInteractions(transfers);
    }
    @Test void outsiderCannotAcceptOrRead() {
        Trade t=trade();status(HttpStatus.FORBIDDEN,()->service.acceptTrade(30,81L));status(HttpStatus.FORBIDDEN,()->service.response(t,30));verifyNoInteractions(transfers);
    }
    @Test void recipientAcceptsAndOnlyTheRequestedModelChangesOwner() {
        Trade t=trade();CardInstance a=offered("LOCKED_TRADE"),b=requested("AVAILABLE"),other=copy(20,3,303L,"AVAILABLE");
        when(instances.findByUserId(20)).thenReturn(List.of(b,other));
        var response=service.acceptTrade(20,81L);
        assertEquals("ACCEPTED",response.status());assertNull(response.offeredCardId());assertNull(response.counterOfferedModelId());
        assertEquals(20,a.getUserId());assertEquals(10,b.getUserId());assertEquals(20,other.getUserId());
        assertEquals("AVAILABLE",a.getStatus());assertEquals("AVAILABLE",b.getStatus());assertNotNull(t.getCompletedAt());
        verify(acceptedCards).save(argThat(row->row.getCardInstanceId().equals(202L)));
        verify(transfers,times(2)).save(any(CardTransfer.class));verify(notifications).trade(NotificationType.TRADE_ACCEPTED,10,20,81L);verify(notifications).trade(NotificationType.TRADE_ACCEPTED,20,10,81L);
    }
    @Test void recipientDeclinesAndFreesOnlyOffer() {
        trade();CardInstance a=offered("LOCKED_TRADE"),b=requested("AVAILABLE");
        assertEquals("DECLINED",service.rejectTrade(20,81L,false).status());assertEquals("AVAILABLE",a.getStatus());assertEquals("AVAILABLE",b.getStatus());
        verify(instances,never()).save(b);verifyNoInteractions(transfers);
    }
    @Test void senderCannotDecline() {
        trade();status(HttpStatus.FORBIDDEN,()->service.rejectTrade(10,81L,false));verifyNoInteractions(transfers,notifications);
    }
    @Test void senderCancelsAndReleasesOfferIdempotently() {
        trade();CardInstance a=offered("LOCKED_TRADE");assertEquals("CANCELLED",service.rejectTrade(10,81L,true).status());
        assertEquals("CANCELLED",service.rejectTrade(10,81L,true).status());assertEquals("AVAILABLE",a.getStatus());
        verify(notifications,times(1)).trade(NotificationType.TRADE_CANCELLED,20,10,81L);verifyNoInteractions(transfers);
    }
    @Test void recipientCannotCancel() {
        trade();status(HttpStatus.FORBIDDEN,()->service.rejectTrade(20,81L,true));verifyNoInteractions(transfers,notifications);
    }
    @Test void expiredTradeCannotBeAccepted() {
        Trade t=trade();t.setExpiresAt(Instant.now().minusSeconds(1));status(HttpStatus.CONFLICT,()->service.acceptTrade(20,81L));verifyNoInteractions(transfers);
    }
    @Test void unavailableAtAcceptanceKeepsProposalAndReservation() {
        Trade t=trade();CardInstance a=offered("LOCKED_TRADE"),b=requested("LOCKED_TRADE");
        status(HttpStatus.CONFLICT,()->service.acceptTrade(20,81L));assertEquals("PENDING",t.getStatus());
        assertEquals("LOCKED_TRADE",a.getStatus());assertEquals(10,a.getUserId());assertEquals(20,b.getUserId());
        verify(acceptedCards,never()).save(any());verifyNoInteractions(transfers,notifications);
    }
    @Test void historicalCounterofferIsNotConsent() {
        Trade t=trade();when(requests.findByTradeId(81L)).thenReturn(List.of());when(acceptedCards.findByTradeId(81L)).thenReturn(List.of(legacyCounter()));
        status(HttpStatus.CONFLICT,()->service.acceptTrade(20,81L));assertEquals("PENDING",t.getStatus());verifyNoInteractions(transfers,notifications);
    }
    @Test void expirationReleasesBothLegacyLocksWithoutTransfer() {
        Trade t=trade();t.setExpiresAt(Instant.now().minusSeconds(1));when(trades.expiredPendingIds(any(Instant.class))).thenReturn(List.of(81L));
        CardInstance a=offered("LOCKED_TRADE"),b=requested("LOCKED_TRADE");when(requests.findByTradeId(81L)).thenReturn(List.of());when(acceptedCards.findByTradeId(81L)).thenReturn(List.of(legacyCounter()));
        service.expire();service.expire();assertEquals("EXPIRED",t.getStatus());assertEquals("AVAILABLE",a.getStatus());assertEquals("AVAILABLE",b.getStatus());
        verify(notifications,times(1)).trade(NotificationType.TRADE_EXPIRED,10,null,81L);verifyNoInteractions(transfers);
    }
}
