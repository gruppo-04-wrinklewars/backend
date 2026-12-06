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
                sample.merge(c.getCardId(),c.getId(),Long::max);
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
            .sorted(Comparator.comparing(Trade::getCreatedAt).reversed()).map(s -> response(s,userId)).toList();
    }
    private static boolean eligiblePlayer(UserAccount u) {
        return u.isActive()&&!u.isDeleted()&&!u.isStaffSetupRequired();
    }
    /** Lock account rows in stable order and refresh their state before a trade mutation. */
    private void lockTradeAccounts(Integer sender,Integer recipient,boolean creation,boolean requireEligible) {
        if(requireEligible&&(sender==null||recipient==null))throw conflict("Account eliminato");
        for(Integer id:java.util.stream.Stream.of(sender,recipient).filter(Objects::nonNull).distinct().sorted().toList()) {
            var account=users.findForUpdate(id);
            if(account.isEmpty()) {
                if(!requireEligible)continue;
                if(creation&&id.equals(recipient))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Giocatore non trovato");
                throw conflict("Account non disponibile");
            }
            UserAccount u=account.get();em.refresh(u,LockModeType.PESSIMISTIC_WRITE);
            if(requireEligible&&!eligiblePlayer(u)) {
                if(creation&&id.equals(recipient))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Giocatore non trovato");
                throw conflict("Un account non e disponibile per lo scambio");
            }
        }
    }
    /** Choose an eligible physical copy server-side using the same quantity rules as BE-90. */
    private CardInstance requestedInstance(Integer owner,Integer model) {
        Long id=tradable(owner).stream().filter(row -> model.equals(row.get("cardId")))
            .map(row -> (Long)row.get("instanceId")).findFirst()
            .orElseThrow(() -> conflict("La carta richiesta non e piu scambiabile"));
        return tradableInstance(owner,id);
    }
    private void refreshCopy(CardInstance card) {em.refresh(card,LockModeType.PESSIMISTIC_WRITE);}
    /** Checks both models, reserves only the sender's physical copy, and persists the requested model. */
    @Transactional
    public TradeResponse sendTrade(Integer senderId,Integer recipientId,Long offeredId,Integer requestedId) {
        if(recipientId==null||recipientId<=0||offeredId==null||offeredId<=0||requestedId==null||requestedId<=0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Seleziona destinatario e entrambe le carte");
        if(senderId.equals(recipientId))throw conflict("Non puoi scegliere te stesso");
        lockTradeAccounts(senderId,recipientId,true,true);
        for(Long pendingId:trades.pendingIdsBySender(senderId)) {
            Trade existing=lockedTrade(pendingId);
            if(!"PENDING".equals(existing.getStatus()))continue;
            if(!Instant.now().isBefore(existing.getExpiresAt()))expireTrade(existing);
            else throw conflict("Puoi avere un solo scambio inviato in attesa");
        }
        CardInstance offered=tradableInstance(senderId,offeredId);
        refreshCopy(offered);tradableInstance(senderId,offeredId);
        // The recipient account lock protects this availability check, but no recipient copy is reserved.
        requestedInstance(recipientId,requestedId);
        Trade trade=trades.save(new Trade(senderId,recipientId,Instant.now().plus(72,java.time.temporal.ChronoUnit.HOURS)));
        offered.setStatus("LOCKED_TRADE");instances.save(offered);
        offers.save(new OfferedTradeCard(trade.getId(),offeredId));
        requests.save(new RequestedTradeCard(trade.getId(),requestedId,(short)1));
        notifications.trade(NotificationType.TRADE_RECEIVED,recipientId,senderId,trade.getId());
        return response(trade,senderId);
    }
    private TradeRepository.Participants tradeParticipants(Long id) {
        return trades.findParticipants(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Scambio non trovato"));
    }
    private void requireTradeActor(Integer senderId,Integer recipientId,Integer actor,boolean sender) {
        if(!actor.equals(sender?senderId:recipientId))throw new ResponseStatusException(HttpStatus.FORBIDDEN,
            sender?"Solo il mittente puo annullare lo scambio":"Solo il destinatario puo rispondere allo scambio");
    }
    /** The recipient rejects; the sender cancels. No counteroffer phase exists. */
    @Transactional
    public TradeResponse rejectTrade(Integer userId,Long id,boolean cancel) {
        var participants=tradeParticipants(id);requireTradeActor(participants.getSenderId(),participants.getRecipientId(),userId,cancel);
        lockTradeAccounts(participants.getSenderId(),participants.getRecipientId(),false,false);
        Trade trade=lockedTrade(id);requireTradeActor(trade.getSenderId(),trade.getRecipientId(),userId,cancel);
        String terminal=cancel?"CANCELLED":"DECLINED";
        if(terminal.equals(trade.getStatus()))return response(trade,userId);
        if(!"PENDING".equals(trade.getStatus()))throw conflict("Scambio non modificabile: "+trade.getStatus());
        if(!Instant.now().isBefore(trade.getExpiresAt())) {
            expireTrade(trade);return response(trade,userId);
        }
        trade.setStatus(terminal);trades.save(trade);releaseTrade(trade);
        notifications.trade(cancel?NotificationType.TRADE_CANCELLED:NotificationType.TRADE_DECLINED,
            cancel?trade.getRecipientId():trade.getSenderId(),userId,id);
        return response(trade,userId);
    }
    /** Recipient consent selects the requested model's eligible copy and atomically transfers both cards. */
    @Transactional
    public TradeResponse acceptTrade(Integer recipient,Long id) {
        var participants=tradeParticipants(id);requireTradeActor(participants.getSenderId(),participants.getRecipientId(),recipient,false);
        lockTradeAccounts(participants.getSenderId(),participants.getRecipientId(),false,true);
        Trade trade=lockedTrade(id);requireTradeActor(trade.getSenderId(),trade.getRecipientId(),recipient,false);requireOpenTrade(trade);
        int sender=trade.getSenderId();
        var requestedRows=requests.findByTradeId(id);
        if(requestedRows.size()!=1||requestedRows.getFirst().getQuantity()!=1||!acceptedCards.findByTradeId(id).isEmpty())
            throw conflict("Proposta precedente non compatibile. Rifiutala o annullala e inviane una nuova");
        int requested=requestedRows.getFirst().getCardId();
        var offeredRows=offers.findByTradeId(id);
        if(offeredRows.size()!=1)throw conflict("Carta offerta non disponibile");
        CardInstance offered=instances.findById(offeredRows.getFirst().getCardInstanceId())
            .orElseThrow(() -> conflict("La carta offerta non esiste piu"));
        CardInstance returned=requestedInstance(recipient,requested);
        if(offered.getId().equals(returned.getId()))throw conflict("Copie non valide");
        // The accounts and trade are already locked. Lock physical rows in stable id order too.
        java.util.stream.Stream.of(offered,returned).sorted(Comparator.comparing(CardInstance::getId)).forEach(this::refreshCopy);
        verifyReservedCopy(offered,sender);
        if(!Objects.equals(requested,returned.getCardId()))throw conflict("La carta richiesta non e piu disponibile");
        tradableInstance(recipient,returned.getId());
        AcceptedTradeCard accepted=new AcceptedTradeCard();accepted.setTradeId(id);accepted.setCardInstanceId(returned.getId());
        acceptedCards.save(accepted);
        offered.setUserId(recipient);offered.setStatus("AVAILABLE");
        returned.setUserId(sender);returned.setStatus("AVAILABLE");
        instances.save(offered);instances.save(returned);
        recordTransfer(id,offered.getId(),sender,recipient);
        recordTransfer(id,returned.getId(),recipient,sender);
        trade.setStatus("ACCEPTED");Instant now=Instant.now();trade.setAcceptedAt(now);trade.setCompletedAt(now);trades.save(trade);
        notifications.trade(NotificationType.TRADE_ACCEPTED,recipient,sender,id);
        notifications.trade(NotificationType.TRADE_ACCEPTED,sender,recipient,id);
        return response(trade,recipient);
    }
    private Trade lockedTrade(Long id) {
        Trade trade=trades.findForUpdate(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND,"Scambio non trovato"));
        // A pre-lock read may have populated the persistence context before another transaction completed.
        em.refresh(trade,LockModeType.PESSIMISTIC_WRITE);
        return trade;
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
    /** Release only still-owned trade-locked copies; legacy counteroffer reservations are included. */
    private void releaseTrade(Trade s) {
        Map<Long,Integer> reserved=new TreeMap<>();
        offers.findByTradeId(s.getId()).forEach(x -> reserved.put(x.getCardInstanceId(),s.getSenderId()));
        acceptedCards.findByTradeId(s.getId()).forEach(x -> reserved.put(x.getCardInstanceId(),s.getRecipientId()));
        for(var entry:reserved.entrySet()) {
            CardInstance card=instances.findById(entry.getKey()).orElse(null);
            if(card==null)continue;
            refreshCopy(card);
            if(Objects.equals(entry.getValue(),card.getUserId())&&"LOCKED_TRADE".equals(card.getStatus())) {
                card.setStatus("AVAILABLE");instances.save(card);
            }
        }
    }
    /** Only participants may see trade history; a physical copy is visible only to its current owner. */
    public TradeResponse response(Trade s,Integer viewer) {
        if(!viewer.equals(s.getSenderId())&&!viewer.equals(s.getRecipientId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Non partecipi a questo scambio");
        CardInstance offered=offers.findByTradeId(s.getId()).stream().findFirst()
            .flatMap(row -> instances.findById(row.getCardInstanceId())).orElse(null);
        Integer requested=requests.findByTradeId(s.getId()).stream().findFirst().map(RequestedTradeCard::getCardId).orElse(null);
        // Accepted rows of a new trade are settlement data, not a counteroffer.
        var legacy=requested==null?acceptedCards.findByTradeId(s.getId()).stream().findFirst():Optional.<AcceptedTradeCard>empty();
        CardInstance legacyCopy=legacy.flatMap(row -> instances.findById(row.getCardInstanceId())).orElse(null);
        Long offeredVisible=offered!=null&&viewer.equals(s.getSenderId())&&viewer.equals(offered.getUserId())?offered.getId():null;
        Long legacyVisible=legacyCopy!=null&&viewer.equals(s.getRecipientId())&&viewer.equals(legacyCopy.getUserId())?legacyCopy.getId():null;
        return TradeResponse.from(s,offeredVisible,requested,offered==null?null:offered.getCardId(),legacyVisible,
            legacyCopy==null?null:legacyCopy.getCardId(),legacy.isPresent(),playerName(s.getSenderId()),playerName(s.getRecipientId()));
    }
    /**
     * Explicit, idempotent upgrade for old open negotiations. Never interprets a historical
     * counteroffer as consent; closed trades and their links remain untouched.
     */
    @Transactional
    public int cancelLegacyPendingTrades() {
        int cancelled=0;
        for(Long id:trades.pendingIds()) {
            Trade trade=lockedTrade(id);
            if(!"PENDING".equals(trade.getStatus()))continue;
            if(!requests.findByTradeId(trade.getId()).isEmpty()&&acceptedCards.findByTradeId(trade.getId()).isEmpty())continue;
            trade.setStatus("CANCELLED");trades.save(trade);releaseTrade(trade);
            notifications.trade(NotificationType.TRADE_CANCELLED,trade.getSenderId(),null,trade.getId());
            notifications.trade(NotificationType.TRADE_CANCELLED,trade.getRecipientId(),null,trade.getId());
            cancelled++;
        }
        return cancelled;
    }
    private void expireTrade(Trade trade) {
        trade.setStatus("EXPIRED");trades.save(trade);releaseTrade(trade);
        notifications.trade(NotificationType.TRADE_EXPIRED,trade.getSenderId(),null,trade.getId());
        notifications.trade(NotificationType.TRADE_EXPIRED,trade.getRecipientId(),null,trade.getId());
    }
    /** Account erasure cancels only pending requests; running battles are left intact. */
    @Transactional
    public void cancelPendingForAccount(Integer userId) {
        for(Long tradeId:trades.pendingIdsForParticipant(userId)) {
            Trade t=lockedTrade(tradeId);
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
        for(Long tradeId:trades.expiredPendingIds(now)) {
            Trade t=lockedTrade(tradeId);
            if("PENDING".equals(t.getStatus()) && !now.isBefore(t.getExpiresAt())) {
                expireTrade(t);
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
