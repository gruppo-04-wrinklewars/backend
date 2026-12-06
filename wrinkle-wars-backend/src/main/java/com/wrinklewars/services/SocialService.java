package com.wrinklewars.services;

import com.wrinklewars.dto.*;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Coordinates challenge and trade state transitions, participant locks and card reservations.
 */
@Service
public class SocialService {
    private final UserAccountRepository users;
    private final DeckRepository decks;
    private final DeckCompositionRepository compositions;
    private final CardInstanceRepository instances;
    private final TradeRepository trades;
    private final ChallengeRepository challenges;
    private final OfferedTradeCardRepository offers;
    private final RequestedTradeCardRepository requests;
    private final AcceptedTradeCardRepository acceptedCards;
    private final CardTransferRepository transfers;
    private final GameService gameService;
    private final EntityManager em;
    private final NotificationService notifications;
    public SocialService(UserAccountRepository users,DeckRepository decks,
        DeckCompositionRepository compositions,CardInstanceRepository instances,
        TradeRepository trades,ChallengeRepository challenges,OfferedTradeCardRepository offers,
        RequestedTradeCardRepository requests,AcceptedTradeCardRepository acceptedCards,
        CardTransferRepository transfers,GameService gameService,EntityManager em,NotificationService notifications) {
        this.users=users;this.decks=decks;this.compositions=compositions;this.instances=instances;
        this.trades=trades;this.challenges=challenges;this.offers=offers;this.requests=requests;
        this.acceptedCards=acceptedCards;this.transfers=transfers;this.gameService=gameService;this.em=em;this.notifications=notifications;
    }
    public ChallengeResponse challengeResponse(Challenge challenge) {
        return ChallengeResponse.from(challenge,"PENDING".equals(challenge.getStatus())&&gameService.isRunning(challenge.getId())).withNames(playerName(challenge.getChallengerId()),playerName(challenge.getOpponentId()));
    }
    public Map<String,Object> battleProgress(Integer userId,Long id) {return gameService.progress(userId,id);}
    private boolean fighting(Integer userId) {
        return challenges.findByChallengerIdOrOpponentIdOrderByCreatedAtDesc(userId,userId)
            .stream().anyMatch(x -> "PENDING".equals(x.getStatus())&&gameService.isRunning(x.getId()));
    }
    private void assertNotFighting(Integer userId) {
        if(fighting(userId))throw conflict("Hai una battaglia in corso: attendi la conclusione prima di altre sfide");
    }
    private ResponseStatusException conflict(String text){return new ResponseStatusException(HttpStatus.CONFLICT,text);}
    private UserAccount other(Integer userId,Integer recipientId) {
        if(userId.equals(recipientId))throw conflict("Non puoi scegliere te stesso");
        return users.findById(recipientId).filter(u -> u.isActive()&&!u.isDeleted()&&!u.isStaffSetupRequired())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Giocatore non trovato"));
    }
    private String playerName(Integer id){return id==null?"Account eliminato":users.findById(id).map(UserAccount::historicalName).orElse("Account eliminato");}
    private void lockUser(Integer id){users.findForUpdate(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Giocatore non trovato"));}
    /**
     * Locks both participant accounts in stable identifier order to avoid inconsistent concurrent updates.
     */
    private void lockParticipants(Integer a,Integer b){if(a==null||b==null)throw conflict("Account eliminato");java.util.stream.Stream.of(a,b).distinct().sorted().forEach(this::lockUser);}
    private void requireActive(Integer id){if(!users.findById(id).map(UserAccount::isActive).orElse(false))throw conflict("Account disattivato");}
    @Transactional
    public List<ChallengeResponse> challenges(Integer userId) {
        expire();return challenges.findByChallengerIdOrOpponentIdOrderByCreatedAtDesc(userId,userId)
            .stream().map(this::challengeResponse).toList();
    }
    /**
     * Checks participants and deck validity, creates a pending challenge and reserves the sender's cards.
     */
    @Transactional
    public ChallengeResponse sendChallenge(Integer senderId,Integer recipientId,Long deckId) {
        lockParticipants(senderId,recipientId);
        requireActive(senderId);
        other(senderId,recipientId);
        expire();
        if(challenges.findAll().stream().anyMatch(s -> senderId.equals(s.getChallengerId())&&"PENDING".equals(s.getStatus())&&!gameService.isRunning(s.getId())))
            throw conflict("Puoi avere una sola sfida inviata in attesa");
        Deck deck=gameService.ownedDeck(senderId,deckId);
        if(!(boolean)gameService.validate(senderId,gameService.ids(deckId)).get("valid"))throw conflict("Mazzo non valido");
        Challenge s=challenges.save(new Challenge(senderId,recipientId,deckId,deck.getGameModeId(),Instant.now().plus(72,java.time.temporal.ChronoUnit.HOURS)));
        gameService.reserve(s,senderId,deckId);
        notifications.challenge(NotificationType.CHALLENGE_RECEIVED,recipientId,senderId,s.getId());
        return challengeResponse(s);
    }
    /**
     * Checks participant authority and releases reservations when a pending challenge is rejected or cancelled.
     */
    @Transactional
    public ChallengeResponse rejectChallenge(Integer userId,Long id,boolean cancel) {
        Challenge s=challenges.findForUpdate(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND,"Sfida non trovata"));
        boolean authorized=cancel?userId.equals(s.getChallengerId()):userId.equals(s.getOpponentId());
        if(!authorized)throw new ResponseStatusException(HttpStatus.FORBIDDEN,
            cancel?"Solo chi ha inviato la sfida puo annullarla":"Solo il destinatario puo rifiutare la sfida");
        if((cancel&&"CANCELLED".equals(s.getStatus()))||(!cancel&&"DECLINED".equals(s.getStatus())))
            return ChallengeResponse.from(s);
        if(gameService.isRunning(s.getId()))throw conflict("La battaglia e gia in corso");
        if(!"PENDING".equals(s.getStatus()))
            throw conflict("Impossibile modificare la sfida #"+id+": stato attuale "+s.getStatus()+". Aggiorna l'elenco.");
        if(Instant.now().isAfter(s.getExpiresAt())) {
            s.setStatus("EXPIRED");challenges.saveAndFlush(s);gameService.release(s);
            notifyChallengeExpiry(s);
            return ChallengeResponse.from(s);
        }
        s.setStatus(cancel?"CANCELLED":"DECLINED");
        challenges.saveAndFlush(s);
        gameService.release(s);
        notifications.challenge(cancel?NotificationType.CHALLENGE_CANCELLED:NotificationType.CHALLENGE_DECLINED,
            cancel?s.getOpponentId():s.getChallengerId(),userId,s.getId());
        return ChallengeResponse.from(s);
    }
    /**
     * Locks participants, validates the pending challenge and starts the battle with the selected deck.
     */
    @Transactional
    public ChallengeResponse acceptChallenge(Integer userId,Long id,Long deckId) {
        Challenge candidate=challenges.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Sfida non trovata"));
        if(!userId.equals(candidate.getOpponentId()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Solo il destinatario può accettare la sfida");
        lockParticipants(userId,candidate.getChallengerId());
        requireActive(userId);
        Challenge s=challenges.findForUpdate(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND,"Sfida non trovata"));
        if(!userId.equals(s.getOpponentId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Solo il destinatario puo accettare la sfida");
        if("COMPLETED".equals(s.getStatus()))return ChallengeResponse.from(s);
        if(gameService.isRunning(s.getId()))throw conflict("Battaglia gia in corso");
        if(!"PENDING".equals(s.getStatus()))
            throw conflict("Impossibile accettare la sfida #"+id+": stato attuale "+s.getStatus());
        if(Instant.now().isAfter(s.getExpiresAt()))
            throw conflict("La sfida #"+id+" e scaduta. Aggiorna l'elenco.");
        if(!users.findById(s.getChallengerId()).map(UserAccount::isActive).orElse(false))
            throw conflict("Lo sfidante ha disattivato il proprio account");
        if(deckId==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Seleziona un mazzo");
        // Lock both players in a deterministic order to prevent concurrent acceptances
        // from starting multiple battles for the same participant.
        assertNotFighting(userId);
        if(fighting(s.getChallengerId()))throw conflict("Lo sfidante sta gia combattendo");
        Challenge started=gameService.startBattle(id,deckId,new java.security.SecureRandom().nextLong());
        notifications.challenge(NotificationType.CHALLENGE_ACCEPTED,started.getChallengerId(),userId,id);
        return challengeResponse(started);
    }
    private Map<Integer,Integer> reservedInDecks(Integer userId) {
        Map<Integer,Integer> max=new HashMap<>();
        for(Deck deck:decks.findByUserIdOrderByUpdatedAtDesc(userId))
            for(DeckComposition c:compositions.findByDeckId(deck.getId()))
                max.merge(c.getCardId(),(int)c.getQuantity(),Math::max);
        return max;
    }
    public List<Map<String,Object>> tradable(Integer userId) {
        Map<Integer,Integer> used=reservedInDecks(userId);
        Set<Long> fighting=gameService.fightingCopies(userId);
        Map<Integer,Long> available=new HashMap<>(),total=new HashMap<>();
        Map<Integer,Long> sample=new HashMap<>();
        for(CardInstance c:instances.findByUserId(userId)) {
            if(!"LOCKED_TRADE".equals(c.getStatus()))total.merge(c.getCardId(),1L,Long::sum);
            if(!"LOCKED_TRADE".equals(c.getStatus()) && !fighting.contains(c.getId())) {
                available.merge(c.getCardId(),1L,Long::sum);
                sample.putIfAbsent(c.getCardId(),c.getId());
            }
        }
        List<Map<String,Object>> result=new ArrayList<>();
        for(var ent:available.entrySet()) {
            long qty=Math.min(ent.getValue(),Math.max(0,total.get(ent.getKey())-used.getOrDefault(ent.getKey(),0)));
            if(qty>0)result.add(Map.of("cardId",ent.getKey(),"quantity",qty,"instanceId",sample.get(ent.getKey())));
        }
        return result;
    }
    /** Returns the same availability used by trade validation, with an explicit public projection. */
    @Transactional(readOnly=true)
    public List<TradableCardResponse> tradableFor(Integer viewerId,Integer targetId) {
        boolean own=viewerId.equals(targetId);
        if(!own)other(viewerId,targetId);
        return tradable(targetId).stream()
            .map(row -> new TradableCardResponse((Integer)row.get("cardId"),
                ((Number)row.get("quantity")).longValue(),own?(Long)row.get("instanceId"):null))
            .sorted(Comparator.comparing(TradableCardResponse::cardId)).toList();
    }
    private CardInstance tradableInstance(Integer userId,Long instanceId) {
        CardInstance card=instances.findById(instanceId).filter(x -> x.getUserId().equals(userId)
            &&!"LOCKED_TRADE".equals(x.getStatus())&&!gameService.fightingCopies(userId).contains(x.getId())).orElseThrow(() -> conflict("Carta non scambiabile"));
        long can=tradable(userId).stream().filter(x -> x.get("cardId").equals(card.getCardId())).count();
        if(can==0)throw conflict("Carta impiegata in un mazzo o bloccata");
        return card;
    }
    @Transactional
    public List<TradeResponse> trades(Integer userId) {
        expire();return trades.findAll().stream()
            .filter(s -> userId.equals(s.getSenderId())||userId.equals(s.getRecipientId()))
            .sorted(Comparator.comparing(Trade::getCreatedAt).reversed()).map(this::response).toList();
    }
    /**
     * Creates an authorized trade request and reserves the offered card copy.
     */
    @Transactional
    public TradeResponse sendTrade(Integer senderId,Integer recipientId,Long offeredId) {
        lockParticipants(senderId,recipientId);requireActive(senderId);other(senderId,recipientId);expire();
        if(trades.findAll().stream().anyMatch(x -> senderId.equals(x.getSenderId())&&"PENDING".equals(x.getStatus())))
            throw conflict("Puoi avere un solo scambio inviato in attesa");
        CardInstance offered=tradableInstance(senderId,offeredId);
        em.lock(offered,LockModeType.PESSIMISTIC_WRITE);
        if("LOCKED_TRADE".equals(offered.getStatus())||gameService.fightingCopies(senderId).contains(offered.getId()))throw conflict("Carta non piu disponibile");
        Trade trade=trades.save(new Trade(senderId,recipientId,Instant.now().plus(72,java.time.temporal.ChronoUnit.HOURS)));
        offered.setStatus("LOCKED_TRADE");instances.save(offered);
        offers.save(new OfferedTradeCard(trade.getId(),offeredId));
        notifications.trade(NotificationType.TRADE_RECEIVED,recipientId,senderId,trade.getId());
        return response(trade);
    }
    /** The recipient selects ONE card; ownership is not yet transferred. */
    @Transactional
    public TradeResponse counterTrade(Integer recipient,Long id,Long ownCardId) {
        Trade candidate=trades.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Scambio non trovato"));
        if(!recipient.equals(candidate.getRecipientId()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Solo il destinatario può proporre la carta in cambio");
        lockParticipants(recipient,candidate.getSenderId());requireActive(recipient);
        Trade trade=lockedTrade(id);
        if(!recipient.equals(trade.getRecipientId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Solo il destinatario puo proporre la carta in cambio");
        requireOpenTrade(trade);
        if(!acceptedCards.findByTradeId(id).isEmpty())
            throw conflict("Hai gia inviato la controproposta. Attendi la risposta del proponente.");
        if(!users.findById(trade.getSenderId()).map(UserAccount::isActive).orElse(false))
            throw conflict("Il proponente ha disattivato il proprio account");
        if(ownCardId==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Seleziona una carta");
        CardInstance outgoing=tradableInstance(recipient,ownCardId);
        // Lock the instance, then recheck the state after the lock: no simultaneous offers
        // can reserve the same physical copy.
        em.lock(outgoing,LockModeType.PESSIMISTIC_WRITE);
        if("LOCKED_TRADE".equals(outgoing.getStatus())||gameService.fightingCopies(recipient).contains(outgoing.getId()))throw conflict("Carta non piu disponibile");
        outgoing.setStatus("LOCKED_TRADE");
        instances.save(outgoing);
        AcceptedTradeCard counter=new AcceptedTradeCard();
        counter.setTradeId(id);counter.setCardInstanceId(ownCardId);
        acceptedCards.save(counter);
        notifications.trade(NotificationType.TRADE_COUNTER_OFFERED,trade.getSenderId(),recipient,id);
        // The original V6 DB CHECK allows PENDING. Counterproposal is detected
        // from the presence of the linked card, without a schema migration.
        return response(trade);
    }
    /**
     * The recipient can reject the initial request; after the counteroffer ONLY
     * the original sender can reject it. The sender may cancel at either phase;
     * the recipient may withdraw a submitted counteroffer.
     */
    @Transactional
    public TradeResponse rejectTrade(Integer userId,Long id,boolean cancel) {
        Trade trade=lockedTrade(id);
        boolean sender=userId.equals(trade.getSenderId());
        boolean recipient=userId.equals(trade.getRecipientId());
        if(!sender&&!recipient)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Non partecipi a questo scambio");
        if(!"PENDING".equals(trade.getStatus())) {
            if((cancel&&"CANCELLED".equals(trade.getStatus())) ||
                (!cancel&&"DECLINED".equals(trade.getStatus())))return response(trade);
            throw conflict("Scambio non modificabile: "+trade.getStatus());
        }
        boolean counterPresent=!acceptedCards.findByTradeId(id).isEmpty();
        if(cancel&&!sender&&!counterPresent)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Il destinatario può ritirare una controproposta già inviata");
        if(!cancel && ((counterPresent&&!sender)||(!counterPresent&&!recipient)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                counterPresent?"Solo il proponente puo rifiutare la controproposta":"Solo il destinatario puo rifiutare la richiesta");
        trade.setStatus(cancel?"CANCELLED":"DECLINED");
        trades.save(trade);
        releaseTrade(trade);
        notifications.trade(cancel?NotificationType.TRADE_CANCELLED:NotificationType.TRADE_DECLINED,
            sender?trade.getRecipientId():trade.getSenderId(),userId,id);
        return response(trade);
    }
    /** Transfer both cards only after final approval by the original sender. */
    @Transactional
    public TradeResponse acceptTrade(Integer sender,Long id) {
        Trade candidate=trades.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Scambio non trovato"));
        if(!sender.equals(candidate.getSenderId()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Solo il proponente originale può accettare la controproposta");
        lockParticipants(sender,candidate.getRecipientId());requireActive(sender);
        Trade trade=lockedTrade(id);
        if(!sender.equals(trade.getSenderId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Solo il proponente originale puo accettare la controproposta");
        requireOpenTrade(trade);
        AcceptedTradeCard counter=acceptedCards.findByTradeId(id).stream().findFirst()
            .orElseThrow(() -> conflict("Il destinatario non ha ancora proposto una carta"));
        if(!users.findById(trade.getRecipientId()).map(UserAccount::isActive).orElse(false))
            throw conflict("Il destinatario ha disattivato il proprio account");
        OfferedTradeCard original=offers.findByTradeId(id).stream().findFirst()
            .orElseThrow(() -> conflict("Carta iniziale non trovata"));
        CardInstance offered=instances.findById(original.getCardInstanceId())
            .orElseThrow(() -> conflict("La carta iniziale non esiste piu"));
        CardInstance returned=instances.findById(counter.getCardInstanceId())
            .orElseThrow(() -> conflict("La carta della controproposta non esiste piu"));
        // The trade row was locked first; these copies cannot be reused by another trade.
        em.lock(offered,LockModeType.PESSIMISTIC_WRITE);
        em.lock(returned,LockModeType.PESSIMISTIC_WRITE);
        verifyReservedCopy(offered,trade.getSenderId());
        verifyReservedCopy(returned,trade.getRecipientId());
        int recipient=trade.getRecipientId();
        offered.setUserId(recipient);offered.setStatus("AVAILABLE");
        returned.setUserId(sender);returned.setStatus("AVAILABLE");
        instances.save(offered);instances.save(returned);
        recordTransfer(id,offered.getId(),sender,recipient);
        recordTransfer(id,returned.getId(),recipient,sender);
        trade.setStatus("ACCEPTED");
        trade.setAcceptedAt(Instant.now());
        trade.setCompletedAt(Instant.now());
        trades.save(trade);
        notifications.trade(NotificationType.TRADE_ACCEPTED,trade.getRecipientId(),sender,id);
        notifications.trade(NotificationType.TRADE_ACCEPTED,sender,trade.getRecipientId(),id);
        return response(trade);
    }
    private Trade lockedTrade(Long id) {
        return trades.findForUpdate(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND,"Scambio non trovato"));
    }
    private void requireOpenTrade(Trade s) {
        if(!"PENDING".equals(s.getStatus()))throw conflict("Scambio non piu disponibile: "+s.getStatus());
        if(!Instant.now().isBefore(s.getExpiresAt()))
            throw conflict("Lo scambio e scaduto. Aggiorna il registro.");
    }
    /**
     * Checks the reserved card before ownership can be transferred.
     */
    private void verifyReservedCopy(CardInstance card,Integer owner) {
        if(!owner.equals(card.getUserId())||!"LOCKED_TRADE".equals(card.getStatus()))
            throw conflict("Una carta della proposta non e piu riservata");
        if(gameService.fightingCopies(owner).contains(card.getId()))throw conflict("Carta impegnata in una battaglia in corso");
        long owned=instances.findByUserId(owner).stream()
            .filter(x -> x.getCardId().equals(card.getCardId()) && (!"LOCKED_TRADE".equals(x.getStatus()) || x.getId().equals(card.getId()))).count();
        if(owned<=reservedInDecks(owner).getOrDefault(card.getCardId(),0))
            throw conflict("Una carta della proposta e ora necessaria a un mazzo");
    }
    private void recordTransfer(Long trade,Long instance,int from,int to) {
        CardTransfer item=new CardTransfer();item.setTradeId(trade);item.setCardInstanceId(instance);
        item.setPreviousOwnerId(from);item.setNewOwnerId(to);item.setTransferredAt(Instant.now());
        transfers.save(item);
    }
    /**
     * Releases the card reservations associated with a trade.
     */
    private void releaseTrade(Trade s) {
        // Both copies are frozen during the counteroffer phase; free both when
        // rejected, cancelled or expired, without touching any other lock type.
        List<Long> reserved=new ArrayList<>();
        offers.findByTradeId(s.getId()).forEach(x -> reserved.add(x.getCardInstanceId()));
        acceptedCards.findByTradeId(s.getId()).forEach(x -> reserved.add(x.getCardInstanceId()));
        for(Long instanceId:reserved) {
            CardInstance card=instances.findById(instanceId).orElse(null);
            if(card!=null && "LOCKED_TRADE".equals(card.getStatus())) {
                card.setStatus("AVAILABLE");instances.save(card);
            }
        }
    }
    public TradeResponse response(Trade s) {
        Long offered=offers.findByTradeId(s.getId()).stream().findFirst()
            .map(OfferedTradeCard::getCardInstanceId).orElse(null);
        Integer requested=requests.findByTradeId(s.getId()).stream().findFirst()
            .map(RequestedTradeCard::getCardId).orElse(null);
        Long counter=acceptedCards.findByTradeId(s.getId()).stream().findFirst()
            .map(AcceptedTradeCard::getCardInstanceId).orElse(null);
        Integer offeredModelId=offered==null?null:instances.findById(offered).map(CardInstance::getCardId).orElse(null);
        Integer counterModelId=counter==null?null:instances.findById(counter).map(CardInstance::getCardId).orElse(null);
        return TradeResponse.from(s,offered,requested,offeredModelId,counter,counterModelId).withNames(playerName(s.getSenderId()),playerName(s.getRecipientId()));
    }
    /** Account erasure cancels only pending requests; running battles are left intact. */
    @Transactional
    public void cancelPendingForAccount(Integer userId) {
        for(Trade candidate:trades.findAll())if("PENDING".equals(candidate.getStatus()) && (userId.equals(candidate.getSenderId())||userId.equals(candidate.getRecipientId()))) {
            Trade t=lockedTrade(candidate.getId());
            if("PENDING".equals(t.getStatus())){t.setStatus("CANCELLED");trades.save(t);releaseTrade(t);
                notifications.trade(NotificationType.TRADE_CANCELLED,userId.equals(t.getSenderId())?t.getRecipientId():t.getSenderId(),userId,t.getId());}
        }
        for(Challenge candidate:challenges.findByChallengerIdOrOpponentIdOrderByCreatedAtDesc(userId,userId)) {
            if(!"PENDING".equals(candidate.getStatus()))continue;
            Challenge c=challenges.findForUpdate(candidate.getId()).orElseThrow();
            if("PENDING".equals(c.getStatus())&&!gameService.isRunning(c.getId())) {
                c.setStatus("CANCELLED");challenges.saveAndFlush(c);gameService.release(c);
                notifications.challenge(NotificationType.CHALLENGE_CANCELLED,userId.equals(c.getChallengerId())?c.getOpponentId():c.getChallengerId(),userId,c.getId());
            }
        }
    }
    /**
     * Expires overdue pending requests and releases their reserved resources.
     */
    @Transactional
    public void expire() {
        Instant now=Instant.now();
        for(Trade candidate:trades.findAll())if("PENDING".equals(candidate.getStatus())&& !now.isBefore(candidate.getExpiresAt())) {
            Trade t=lockedTrade(candidate.getId());
            if("PENDING".equals(t.getStatus()) && !now.isBefore(t.getExpiresAt())) {
                t.setStatus("EXPIRED");trades.save(t);releaseTrade(t);
                notifications.trade(NotificationType.TRADE_EXPIRED,t.getSenderId(),null,t.getId());
                notifications.trade(NotificationType.TRADE_EXPIRED,t.getRecipientId(),null,t.getId());
            }
        }
        for(Challenge candidate:challenges.findAll())if("PENDING".equals(candidate.getStatus())&&!gameService.isRunning(candidate.getId())&&!now.isBefore(candidate.getExpiresAt())) {
            Challenge s=challenges.findForUpdate(candidate.getId()).orElseThrow();
            if("PENDING".equals(s.getStatus())&&!gameService.isRunning(s.getId())&&!now.isBefore(s.getExpiresAt())) {
                s.setStatus("EXPIRED");challenges.saveAndFlush(s);gameService.release(s);
                notifyChallengeExpiry(s);
            }
        }
    }
    private void notifyChallengeExpiry(Challenge s) {
        notifications.challenge(NotificationType.CHALLENGE_EXPIRED,s.getChallengerId(),null,s.getId());
        notifications.challenge(NotificationType.CHALLENGE_EXPIRED,s.getOpponentId(),null,s.getId());
    }
}
