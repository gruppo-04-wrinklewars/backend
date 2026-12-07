package com.wrinklewars.services;
import com.wrinklewars.engine.BaseGameEngine;
import com.wrinklewars.engine.RewardSlotPolicy;

import com.wrinklewars.dto.*;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import java.util.*;
import java.util.stream.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Coordinates deck validation, card reservations, battle lifecycle and reward settlement.
 */
@Service
public class GameService {
    private final CardCatalogRepository catalog;
    private final ElderCardRepository elders;
    private final CardInstanceRepository instances;
    private final DeckRepository decks;
    private final DeckCompositionRepository compositions;
    private final GameModeConfigurationRepository gameModes;
    private final FactionCatalogRepository factions;
    private final RarityCatalogRepository rarity;
    private final ChallengeRepository challenges;
    private final ActiveBattleRepository activeBattles;
    private final ChallengeCardSnapshotRepository snapshot;
    private final UserAccountRepository users;
    private final EconomyService economyService;
    private final ObjectMapper json;
    private final NotificationService notifications;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;
    public GameService(CardCatalogRepository catalog,ElderCardRepository elders,
        CardInstanceRepository instances,DeckRepository decks,
        DeckCompositionRepository compositions,GameModeConfigurationRepository gameModes,
        FactionCatalogRepository factions,RarityCatalogRepository rarity,
        ChallengeRepository challenges,ActiveBattleRepository activeBattles,ChallengeCardSnapshotRepository snapshot,
        UserAccountRepository users,EconomyService economyService,ObjectMapper json,NotificationService notifications) {
        this.catalog=catalog;this.elders=elders;this.instances=instances;this.decks=decks;
        this.compositions=compositions;this.gameModes=gameModes;this.factions=factions;
        this.rarity=rarity;this.challenges=challenges;this.activeBattles=activeBattles;this.snapshot=snapshot;
        this.users=users;this.economyService=economyService;this.json=json;this.notifications=notifications;
    }
    public UserAccount lockPlayer(Integer id) {
        return users.findForUpdate(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Giocatore non trovato"));
    }
    /**
     * Rejects deck modifications while the deck is reserved by an incompatible operation.
     */
    private void requireDeckEditable(Integer userId) {
        if (!lockPlayer(userId).isActive()) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Account disattivato");
        if (challenges.findByChallengerIdOrOpponentIdOrderByCreatedAtDesc(userId,userId).stream().anyMatch(c -> "PENDING".equals(c.getStatus()) && activeBattles.existsById(c.getId())))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Non puoi modificare o eliminare i mazzi durante una battaglia");
    }
    public Set<Long> fightingCopies(Integer userId) {
        return snapshot.findInstancesInActiveBattlesForUser(userId).stream().filter(Objects::nonNull).collect(Collectors.toSet());
    }
    /**
     * Clears card locks that no longer correspond to active reservations.
     */
    @Transactional
    public void clearObsoleteLocks() { instances.releaseObsoleteChallengeLocks(); }
    /**
     * Checks the selected deck against ownership, availability and the configured deck rules.
     */
    public Map<String,Object> validate(Integer userId,List<Long> ids,GameMode mode) {
        requireBaseMode(mode);
        return validate(userId,ids);
    }
    private static void requireBaseMode(GameMode mode) {
        if(mode==GameMode.AILMENTS)throw new ResponseStatusException(HttpStatus.CONFLICT,"Acciacchi in arrivo");
    }
    /** Exposes the same configured rarity limits that deck validation reads. */
    @Transactional(readOnly=true)
    public GameRules rules() {
        Map<Rarity,Integer> limits=new EnumMap<>(Rarity.class), copies=new EnumMap<>(Rarity.class);
        for(Rarity code:Rarity.values()) {
            RarityCatalog configured=rarity.findByNameIgnoreCase(code.name()).orElseThrow();
            Short limit=configured.getMaxCardsPerDeck();
            limits.put(code,limit==null?null:limit.intValue());
            copies.put(code,configured.getMaxCopiesPerCard().intValue());
        }
        return new GameRules(15,20,90,5,1,2,20,40,Collections.unmodifiableMap(limits),Collections.unmodifiableMap(copies),10,100,RewardSlotPolicy.DAILY_LIMIT);
    }
    /** Matches existing composition validation: saved decks may share copies, trade locks are excluded. */
    public static boolean deckCopyAvailable(CardInstance instance) {return !"LOCKED_TRADE".equals(instance.getStatus());}
    public Map<String,Object> validate(Integer userId,List<Long> ids) {
        List<String> errors=new ArrayList<>();
        List<Long> cards=ids==null?List.of():ids;
        Map<Integer,Long> count=cards.stream().filter(id->id!=null&&id>0&&id<=Integer.MAX_VALUE).collect(
            Collectors.groupingBy(Long::intValue,Collectors.counting()));
        if(cards.stream().anyMatch(id -> id==null || id<=0 || id>Integer.MAX_VALUE))errors.add("Il mazzo contiene una carta non valida");
        if(cards.size()<15||cards.size()>20)errors.add("Il mazzo deve contenere 15–20 anziani");


        Map<Integer,Long> owned=instances.findByUserId(userId).stream()
            .filter(GameService::deckCopyAvailable)
            .collect(Collectors.groupingBy(CardInstance::getCardId,Collectors.counting()));
        Map<Integer,Integer> factions=new HashMap<>(),rarities=new HashMap<>();int weight=0;
        for(var row:count.entrySet()) {
            ElderCard c=elders.findByCardId(row.getKey()).orElse(null);
            if(c==null||!c.isActive()) {errors.add("Carta non combattente o inesistente: "+row.getKey());continue;}
            int q=row.getValue().intValue();
            if(owned.getOrDefault(row.getKey(),0L)<q)errors.add("Copie libere insufficienti (carte in scambio escluse): "+row.getKey());
            RarityCatalog r=rarity.findById(c.getRarityId()).orElseThrow();
            if(q>r.getMaxCopiesPerCard())errors.add("Superato limite copie: "+row.getKey());
            factions.merge(c.getFactionId(),q,Integer::sum);
            rarities.merge(c.getRarityId(),q,Integer::sum);
            weight+=(c.getAtk()+c.getHp())*q;
        }
        for(int value:factions.values()) if(value>cards.size()/2){errors.add("Una fazione supera metà del mazzo");break;}
        for(var row:rarities.entrySet()) {
            Short max=rarity.findById(row.getKey()).orElseThrow().getMaxCardsPerDeck();
            if(max!=null&&row.getValue()>max)errors.add("Troppe carte della stessa rarità");
        }
        int limit=90+5*cards.size();
        if(weight>limit)errors.add("Peso "+weight+" maggiore di "+limit);
        return Map.of("valid",errors.isEmpty(),"weight",weight,"maxWeight",limit,
            "count",cards.size(),"maxFaction",cards.size()/2,"errors",errors);
    }
    /**
     * Rejects a deck that does not satisfy the validation rules.
     */
    private void requireValid(Integer userId,List<Long> cards) {
        Map<String,Object> v=validate(userId,cards);
        if(!(boolean)v.get("valid"))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,String.join("; ",(List<String>)v.get("errors")));
    }
    /**
     * Validates and persists a player-owned deck and its composition.
     */
    @Transactional
    public DeckSummary save(Integer ownerId,Long id,DeckRequest req) {
        if(id!=null)requireDeckEditable(ownerId);
        else if(!lockPlayer(ownerId).isActive())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Account disattivato");
        if(req==null||req.name()==null||req.name().isBlank()||req.name().length()>100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nome del mazzo non valido");
        requireBaseMode(req.mode());
        requireValid(ownerId,req.cardIds());
        Integer base=gameModes.findByNameIgnoreCase("BASE").orElseThrow().getId();
        Deck deck;
        if(id==null) {
            if(decks.countByUserId(ownerId)>=10)throw new ResponseStatusException(HttpStatus.CONFLICT,"Massimo 10 mazzi");
            deck=new Deck(ownerId,req.name().trim(),base);
        } else deck=decks.findById(id).filter(x->x.getUserId().equals(ownerId))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Mazzo non trovato"));
        deck.setName(req.name().trim());deck.setUpdatedAt(Instant.now());
        deck = decks.saveAndFlush(deck);
        compositions.deleteAll(compositions.findByDeckId(deck.getId()));compositions.flush();
        Map<Integer,Long> counts=req.cardIds().stream().collect(Collectors.groupingBy(Long::intValue,Collectors.counting()));
        for(var entry:counts.entrySet())compositions.save(new DeckComposition(deck.getId(),entry.getKey(),entry.getValue().shortValue()));
        return summary(deck);
    }
    public List<DeckSummary> list(Integer userId) {
        return decks.findByUserIdOrderByUpdatedAtDesc(userId).stream().map(this::summary).toList();
    }
    public DeckSummary detail(Integer userId,Long id) {return summary(ownedDeck(userId,id));}
    /**
     * Resolves a deck only when it belongs to the requesting account.
     */
    public Deck ownedDeck(Integer userId,Long id) {
        return decks.findById(id).filter(x -> x.getUserId().equals(userId))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Mazzo non trovato"));
    }
    public List<Long> ids(Long id) {
        return compositions.findByDeckId(id).stream()
            .flatMap(c -> Collections.nCopies(c.getQuantity().intValue(),c.getCardId().longValue()).stream()).toList();
    }
    public DeckSummary summary(Deck deck) {
        return new DeckSummary(deck.getId(),deck.getName(),GameMode.BASE,ids(deck.getId()));
    }
    @Transactional
    public DeckSummary rename(Integer userId,Long id,String name) {
        requireDeckEditable(userId);
        Deck deck=ownedDeck(userId,id);
        if(name==null||name.isBlank()||name.length()>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nome non valido");
        deck.setName(name.trim());deck.setUpdatedAt(Instant.now());return summary(decks.save(deck));
    }
    @Transactional
    public void delete(Integer userId,Long id) {
        requireDeckEditable(userId);
        ownedDeck(userId,id);
        // Snapshot preserves battle even when the original deck has been deleted.
        for(Challenge item:challenges.findAll()) {
            boolean changed=false;
            if(id.equals(item.getChallengerDeckId())){item.setChallengerDeckId(null);changed=true;}
            if(id.equals(item.getOpponentDeckId())){item.setOpponentDeckId(null);changed=true;}
            if(changed)challenges.save(item);
        }
        challenges.flush();compositions.deleteAll(compositions.findByDeckId(id));compositions.flush();decks.deleteById(id);
    }
    /**
     * Records card reservations for a challenge so the selected copies cannot be reused incompatibly.
     */
    @Transactional
    public List<ChallengeCardSnapshot> reserve(Challenge challenge,Integer ownerId,Long deckId) {
        if(em!=null)em.lock(gameModes.findByNameIgnoreCase("BASE").orElseThrow(),jakarta.persistence.LockModeType.PESSIMISTIC_READ);
        requireValid(ownerId,ids(deckId));
        List<ChallengeCardSnapshot> saved=new ArrayList<>();
        Set<Long> consumed=new HashSet<>();
        List<CardInstance> ownedInstances=instances.findByUserId(ownerId);
        short sequence=1;
        for(Long cardId:ids(deckId)) {
            CardInstance instance=ownedInstances.stream()
                .filter(i -> i.getCardId().equals(cardId.intValue())&&!consumed.contains(i.getId()))
                .filter(i -> !"LOCKED_TRADE".equals(i.getStatus()))
                .sorted(Comparator.comparing(CardInstance::getId))
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                    "Non hai copie utilizzabili di '"+catalog.findById(cardId.intValue()).map(CardCatalog::getName).orElse("carta #"+cardId)+"'. Una copia potrebbe essere bloccata da uno scambio."));
            consumed.add(instance.getId());
            ElderCard card=elders.findByCardId(cardId.intValue()).orElseThrow();
            CardCatalog cardCatalog=this.catalog.findById(cardId.intValue()).orElseThrow();
            ChallengeCardSnapshot s=new ChallengeCardSnapshot();s.setChallengeId(challenge.getId());s.setUserId(ownerId);
            s.setCardInstanceId(instance.getId());s.setCardId(cardId.intValue());s.setCardTypeId(cardCatalog.getCardTypeId());
            s.setSequence(sequence++);s.setCardNameSnapshot(cardCatalog.getName());
            s.setFactionSnapshotId(card.getFactionId());s.setRaritySnapshotId(card.getRarityId());
            s.setAtkSnapshot(card.getAtk());s.setHpSnapshot(card.getHp());saved.add(snapshot.save(s));
        }
        return saved;
    }
    /**
     * Releases the card reservations held for a challenge.
     */
    @Transactional
    public void release(Challenge challenge) {
        Set<Long> stillReserved=snapshot.findInstancesInActiveBattles().stream().filter(Objects::nonNull).collect(Collectors.toSet());
        for(ChallengeCardSnapshot item:snapshot.findByChallengeIdOrderBySequence(challenge.getId())) {
            CardInstance card=item.getCardInstanceId()==null?null:instances.findById(item.getCardInstanceId()).orElse(null);
            if(card!=null&&"LOCKED_CHALLENGE".equals(card.getStatus())&&!stillReserved.contains(card.getId())) {
                card.setStatus("AVAILABLE");instances.save(card);
            }
        }
    }
    /** Acceptance starts a persistent server-side battle at 500 ms per turn. */
    @Transactional
    public Challenge startBattle(Long id,Long deckId,long seed) {
        Challenge challenge=challenges.findForUpdate(id).orElseThrow();
        if(!"PENDING".equals(challenge.getStatus())||activeBattles.existsById(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"La sfida non e piu in attesa");
        if(em!=null)em.lock(gameModes.findByNameIgnoreCase("BASE").orElseThrow(),jakarta.persistence.LockModeType.PESSIMISTIC_READ);
        for (ChallengeCardSnapshot item : snapshot.findByChallengeIdOrderBySequence(id)) {
            if(!elders.findByCardId(item.getCardId()).map(ElderCard::isActive).orElse(false))
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Una carta della sfida è stata ritirata. Annulla la richiesta e inviane una nuova.");
        }
        Integer receiver=challenge.getOpponentId();
        Deck deck=ownedDeck(receiver,deckId);
        reserve(challenge,receiver,deck.getId());
        List<BaseGameEngine.Fighter> first=fighters(challenge.getId(),challenge.getChallengerId());
        List<BaseGameEngine.Fighter> second=fighters(challenge.getId(),receiver);
        BaseGameEngine.Outcome result=BaseGameEngine.play(first,second,seed);
        String log;
        try {
            Map<String,Object> data=new LinkedHashMap<>();data.put("seed",seed);data.put("turns",result.history());
            log=json.writeValueAsString(data);
        } catch(Exception ex){throw new IllegalStateException("Impossibile serializzare la battaglia",ex);}
        // Pending snapshots do not own or reserve physical cards. When play starts,
        // freeze only copies still owned by the participant who supplied the snapshot.
        // A pre-existing trade reservation remains intact but cannot be finalized while fighting.
        for (ChallengeCardSnapshot item : snapshot.findByChallengeIdOrderBySequence(id)) {
            if(item.getCardInstanceId()==null)continue;
            instances.findById(item.getCardInstanceId()).filter(c -> item.getUserId().equals(c.getUserId()) && "AVAILABLE".equals(c.getStatus())).ifPresent(c -> {
                c.setStatus("LOCKED_CHALLENGE"); instances.save(c);
            });
        }
        Instant start=Instant.now();
        Integer winner=result.winner()==null?null:result.winner()==0?challenge.getChallengerId():receiver;
        activeBattles.save(new ActiveBattle(id,start,result.turns(),seed,
            result.houseA(),result.houseB(),result.reason(),winner,log));
        challenge.setOpponentDeckId(deckId);
        challenge.setAcceptedAt(start);
        // Retain the challenge's PENDING status while the separate battle row
        // tracks the in-progress simulation independently of the challenge row.
        return challenges.saveAndFlush(challenge);
    }
    /** Closing the browser does not stop battle settlement and reward allocation. */
    @Transactional
    public void completeDueBattles() {
        List<ActiveBattle> due=activeBattles.findByExpectedEndAtLessThanEqual(Instant.now()).stream()
            .sorted(Comparator.comparing(ActiveBattle::getExpectedEndAt).thenComparing(ActiveBattle::getChallengeId)).toList();
        // Consistent account lock order, before locking challenge rows. Settlement is idempotent.
        due.stream().map(b -> challenges.findById(b.getChallengeId()).orElse(null)).filter(Objects::nonNull)
            .flatMap(c -> Stream.of(c.getChallengerId(),c.getOpponentId())).filter(Objects::nonNull).distinct().sorted().forEach(users::findForUpdate);
        // Re-read rows after acquiring account locks: erasure may have detached a participant.
        if(em!=null)em.clear();
        for(ActiveBattle candidate:due) {
            Challenge challenge=challenges.findForUpdate(candidate.getChallengeId()).orElse(null);
            ActiveBattle battle=activeBattles.findById(candidate.getChallengeId()).orElse(null);
            if(battle==null)continue;
            if(challenge==null||!"PENDING".equals(challenge.getStatus()))continue;
            challenge.setSeed(battle.getSeed());challenge.setEngineVersion("base-1");
            challenge.setResultJson(battle.getOutcomeJson());
            challenge.setTotalTurns(battle.getTotalTurns().shortValue());
            challenge.setChallengerHousePoints(battle.getChallengerHousePoints().shortValue());
            challenge.setOpponentHousePoints(battle.getOpponentHousePoints().shortValue());
            challenge.setEndReason(battle.getEndReason());
            challenge.setWinnerId(battle.getWinnerId());
            challenge.setCompletedAt(battle.getExpectedEndAt());
            challenge.setStatus("COMPLETED");
            challenges.saveAndFlush(challenge);
            boolean draw=battle.getWinnerId()==null&&!challenge.isDeletedWinner();
            int rewardA=draw?5:challenge.getChallengerId()!=null&&challenge.getChallengerId().equals(battle.getWinnerId())?15:0;
            int rewardB=draw?5:challenge.getOpponentId()!=null&&challenge.getOpponentId().equals(battle.getWinnerId())?15:0;
            grant(challenge.getChallengerId(),challenge.getOpponentId(),challenge,rewardA);
            grant(challenge.getOpponentId(),challenge.getChallengerId(),challenge,rewardB);
            release(challenge);
            notifications.challenge(NotificationType.BATTLE_COMPLETED,challenge.getChallengerId(),challenge.getOpponentId(),challenge.getId());
            notifications.challenge(NotificationType.BATTLE_COMPLETED,challenge.getOpponentId(),challenge.getChallengerId(),challenge.getId());
        }
    }
    /** Expose only turns already elapsed; never leak the final outcome early. */
    @Transactional(readOnly=true)
    public boolean isRunning(Long id){
        return activeBattles.existsById(id) && challenges.findById(id).map(x->"PENDING".equals(x.getStatus())).orElse(false);
    }
    /**
     * Returns the current battle progress for an authorized participant.
     */
    public Map<String,Object> progress(Integer userId,Long id) {
        Challenge challenge=challenges.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(!userId.equals(challenge.getChallengerId())&&!userId.equals(challenge.getOpponentId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Questa battaglia non ti appartiene");
        boolean mineFirst=userId.equals(challenge.getChallengerId());
        ActiveBattle battle=activeBattles.findById(id).orElse(null);
        if(battle==null)throw new ResponseStatusException(HttpStatus.CONFLICT,"Battaglia non ancora avviata");
        boolean completed="COMPLETED".equals(challenge.getStatus());
        if(!completed&&!"PENDING".equals(challenge.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Battaglia non disponibile");
        int passed=(int)Math.max(0,java.time.Duration.between(battle.getStartedAt(),Instant.now()).toMillis()/500);
        int visible=completed?battle.getTotalTurns():Math.min(battle.getTotalTurns(),passed);
        try {
            com.fasterxml.jackson.databind.JsonNode nodes=json.readTree(battle.getOutcomeJson()).path("turns");
            List<Object> turns=new ArrayList<>();
            for(int i=0;i<Math.min(visible,nodes.size());i++)
                turns.add(json.convertValue(nodes.get(i),Map.class));
            Map<String,Object> result=new LinkedHashMap<>();
            result.put("id",id);result.put("status",completed?"COMPLETED":"IN_PROGRESS");
            result.put("startedAt",battle.getStartedAt());result.put("finishesAt",battle.getExpectedEndAt());
            result.put("visibleTurns",turns.size());result.put("totalTurns",battle.getTotalTurns());
            result.put("turns",turns);result.put("isChallenger",mineFirst);
            Map<?,?> last=turns.isEmpty()?null:(Map<?,?>)turns.get(turns.size()-1);
            int casaA=last==null?20:((Number)last.get("playerHousePoints")).intValue();
            int casaB=last==null?20:((Number)last.get("opponentHousePoints")).intValue();
            result.put("myHouse",mineFirst?casaA:casaB);
            result.put("otherHouse",mineFirst?casaB:casaA);
            if(completed){
                result.put("outcome",challenge.outcomeFor(userId));
                result.put("winnerId",battle.getWinnerId());
                result.put("reason",challenge.getEndReason());
            }
            return result;
        }catch(com.fasterxml.jackson.core.JsonProcessingException ex){throw new IllegalStateException("Log battaglia corrotto",ex);}
    }
    private List<BaseGameEngine.Fighter> fighters(Long challengeId,Integer userId) {
        return snapshot.findByChallengeIdOrderBySequence(challengeId).stream()
            .filter(s -> s.getUserId().equals(userId))
            .map(s -> new BaseGameEngine.Fighter(s.getCardId(),s.getCardNameSnapshot(),
                factions.findById(s.getFactionSnapshotId()).orElseThrow().getName(),s.getAtkSnapshot(),s.getHpSnapshot()))
            .toList();
    }
    private List<String> previousOpponents(Integer userId, Instant completedAt, Long excludedId) {
        LocalDate day=completedAt.atZone(EconomyService.ROMA).toLocalDate();
        return challenges.dailyRewardRows(userId,day.atStartOfDay(EconomyService.ROMA).toInstant(),
                day.plusDays(1).atStartOfDay(EconomyService.ROMA).toInstant()).stream()
            .filter(c -> !Objects.equals(c.getId(),excludedId))
            .filter(c -> excludedId==null || c.getCompletedAt().isBefore(completedAt) ||
                (c.getCompletedAt().equals(completedAt) && c.getId().compareTo(excludedId)<0))
            .map(c -> {
                Integer opponent=userId.equals(c.getChallengerId())?c.getOpponentId():c.getChallengerId();
                return opponent!=null?"user:"+opponent:"erased:"+(c.getErasedOpponentSlotKey()==null?c.getId():c.getErasedOpponentSlotKey());
            }).distinct().toList();
    }
    /**
     * Counts distinct opponents for the applicable daily reward window.
     */
    public int usedSlotsToday(Integer userId) {
        return RewardSlotPolicy.usedSlots(previousOpponents(userId,Instant.now(),null));
    }
    /**
     * Applies battle rewards under the configured eligibility and economy rules.
     */
    private void grant(Integer userId,Integer opponent,Challenge challenge,int reward) {
        if(userId==null || reward<=0 || !RewardSlotPolicy.eligible(previousOpponents(userId,challenge.getCompletedAt(),challenge.getId()),challenge.opponentSlotKey(userId)))return;
        UserAccount user=users.findById(userId).orElseThrow();
        if(!user.isDeleted()) economyService.recordTransaction(user,reward,"CHALLENGE_REWARD",challenge.getId(),null,opponent);
    }
    /** Reads only completed battle summary fields with a SQL-level limit. */
    @Transactional(readOnly=true)
    public List<BattleSummary> history(Integer userId,int page,int limit) {
        return challenges.history(userId,HistoryPage.of(page,limit)).stream().map(BattleSummary::from).toList();
    }
    public Map<String,Object> match(Integer userId,Challenge s) {
        if(!userId.equals(s.getChallengerId())&&!userId.equals(s.getOpponentId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Partita privata");
        if(!"COMPLETED".equals(s.getStatus()))throw new ResponseStatusException(HttpStatus.CONFLICT,"La partita non è ancora conclusa");
        boolean first=userId.equals(s.getChallengerId());
        Map<String,Object> data=new LinkedHashMap<>();data.put("id",s.getId());data.put("seed",s.getSeed());
        Integer opponent=first?s.getOpponentId():s.getChallengerId();
        data.put("opponentName",opponent==null?"Account eliminato":users.findById(opponent).map(UserAccount::historicalName).orElse("Account eliminato"));
        data.put("mode","BASE");data.put("isChallenger",first);data.put("createdAt",s.getCompletedAt());
        data.put("playerHousePoints",first?s.getChallengerHousePoints():s.getOpponentHousePoints());
        data.put("opponentHousePoints",first?s.getOpponentHousePoints():s.getChallengerHousePoints());
        data.put("turns",s.getTotalTurns());data.put("winnerId",s.getWinnerId());
        data.put("outcome",s.outcomeFor(userId));
        data.put("reason",s.getEndReason());
        data.put("historyJson",s.getResultJson());
        // Decode the stored log only after participant and completion checks. Keep the legacy
        // string for clients still migrating, including any historical fields not in the DTO.
        try {
            Map<?,?> stored=json.readValue(s.getResultJson(),Map.class);
            data.put("replay",PlayerApiContracts.BattleReplay.from(s.getSeed(),s.getEngineVersion(),s.getAcceptedAt(),s.getCompletedAt(),stored));
        }catch(com.fasterxml.jackson.core.JsonProcessingException ex){throw new IllegalStateException("Log battaglia corrotto",ex);}
        return data;
    }
}
