package com.wrinklewars.services;

import com.wrinklewars.entities.*;
import com.wrinklewars.dto.*;
import com.wrinklewars.repositories.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Coordinates pack availability, purchases, inventory and opening under the applicable transaction and ownership rules.
 */
@Service
public class ShopService {
    private final UserAccountRepository users;
    private final CardPackRepository packs;
    private final PackPurchaseRepository purchases;
    private final ElderCardRepository elders;
    private final RarityCatalogRepository rarity;
    private final FactionCatalogRepository factions;
    private final ElderPackContentsRepository elderContents;
    private final PurchasedCardRepository purchasedCards;
    private final CardInstanceRepository instances;
    private final CatalogService catalog;
    private final EconomyService economyService;
    private final EntityManager em;
    private final Random random=new java.security.SecureRandom();
    public ShopService(UserAccountRepository users, CardPackRepository packs,
        PackPurchaseRepository purchases,ElderCardRepository elders,
        RarityCatalogRepository rarity,FactionCatalogRepository factions,
        PurchasedCardRepository purchasedCards,CardInstanceRepository instances,
        CatalogService catalog,EconomyService economyService,EntityManager em,
        ElderPackContentsRepository elderContents) {
        this.users=users;this.packs=packs;this.purchases=purchases;
        this.elders=elders;this.rarity=rarity;this.factions=factions;
        this.purchasedCards=purchasedCards;this.instances=instances;
        this.catalog=catalog;this.economyService=economyService;this.em=em;this.elderContents=elderContents;
    }
    /**
     * Acquires a shared configuration lock before reading eligible shop content.
     */
    private void catalogReadLock(){GameModeConfiguration mode=em.createQuery("select m from GameModeConfiguration m where m.name = 'BASE'",GameModeConfiguration.class).getSingleResult();em.lock(mode,LockModeType.PESSIMISTIC_READ);}
    /**
     * Resolves the requested pack against the configured base-game catalog.
     */
    private boolean basePack(CardPack p) {
        return "BASE".equalsIgnoreCase(em.find(GameModeConfiguration.class,p.getGameModeId()).getName());
    }
    /** Full ownership totals and copy counts consistent with deck composition validation. */
    @Transactional(readOnly=true)
    public List<CollectionCardData> collection(Integer userId) {
        var grouped=instances.findByUserId(userId).stream().collect(java.util.stream.Collectors.groupingBy(CardInstance::getCardId));
        Set<Integer> eligible=elders.findAll().stream().filter(ElderCard::isActive).map(ElderCard::getCardId).collect(java.util.stream.Collectors.toSet());
        return grouped.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(entry->{
            long available=eligible.contains(entry.getKey())?entry.getValue().stream().filter(GameService::deckCopyAvailable).count():0;
            return new CollectionCardData(entry.getKey(),entry.getValue().size(),available);
        }).toList();
    }
    private PackData packData(CardPack pack) {
        List<String> rarities=new ArrayList<>();
        elderContents.findAll().stream().filter(q->q.getPackId().equals(pack.getId()))
            .sorted(Comparator.comparing(ElderPackContents::getRarityId)).forEach(q -> {
                String name=rarity.findById(q.getRarityId()).orElseThrow().getName();
                for(int i=0;i<q.getQuantity();i++)rarities.add(name);
            });
        if(!basePack(pack))em.createQuery("select q from ConsumablePackContents q where q.packId = :id order by q.consumableCategoryId",ConsumablePackContents.class).setParameter("id",pack.getId()).getResultList().forEach(q->{String name=em.find(ConsumableCategory.class,q.getConsumableCategoryId()).getName();for(int i=0;i<q.getQuantity();i++)rarities.add(name);});
        Map<String,Integer> counts=new LinkedHashMap<>();
        rarities.forEach(kind->counts.merge(kind,1,Integer::sum));
        var content=counts.entrySet().stream().map(e->new PackData.PackContent(e.getKey(),e.getValue())).toList();
        return new PackData(pack.getName(),pack.getPriceCredits(),List.copyOf(rarities),pack.getId(),CatalogImageService.packUrl(em,pack.getId()),pack.getDescription(),basePack(pack),pack.getDisplayName(),content);
    }
    @Transactional(readOnly=true)
    public List<PackData> packs() {
        return packs.findAll().stream().filter(CardPack::isActive)
            .sorted(Comparator.comparing(CardPack::getId)).map(this::packData).toList();
    }
    /**
     * Checks account resources and pack availability before recording the purchase and debit.
     */
    @Transactional
    public PurchaseResult purchase(Integer userId,String code) {
        UserAccount user=users.findForUpdate(userId).orElseThrow();
        if(!user.isActive())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Account disattivato");
        catalogReadLock();
        CardPack pack=packs.findByName(code==null?"":code.toUpperCase(Locale.ROOT))
            .filter(CardPack::isActive).filter(this::basePack)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,"Pacchetto non disponibile"));
        if(user.getCreditBalance()<pack.getPriceCredits()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Crediti insufficienti");
        PackPurchase acquired=purchases.save(new PackPurchase(userId,pack.getId(),pack.getPriceCredits()));
        economyService.recordTransaction(user,-pack.getPriceCredits(),"PACK_PURCHASE",null,acquired.getId(),null);
        return new PurchaseResult(acquired.getId(),pack.getName(),pack.getPriceCredits(),user.getCreditBalance(),acquired.getStatus(),CatalogImageService.packUrl(em,pack.getId()),true,pack.getDisplayName(),pack.getId());
    }
    /**
     * Lists the requesting player's pack inventory.
     */
    @Transactional(readOnly=true)
    public List<PurchaseResult> inventory(Integer userId) {
        return purchases.findByUserIdOrderByPurchasedAtDesc(userId).stream()
            .filter(x -> "UNOPENED".equals(x.getStatus()))
            .map(x -> {
                CardPack model=packs.findById(x.getPackId()).orElseThrow();
                return new PurchaseResult(x.getId(),model.getName(),x.getCreditsSpent(),users.findById(userId).orElseThrow().getCreditBalance(),x.getStatus(),CatalogImageService.packUrl(em,model.getId()),basePack(model),model.getDisplayName(),model.getId());
            }).toList();
    }
    /**
     * Checks ownership and unopened state before allocating cards and recording the opening.
     */
    @Transactional
    public List<CardData> open(Integer userId,Long packId) {
        if(!users.findForUpdate(userId).orElseThrow().isActive())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Account disattivato");
        catalogReadLock();
        PackPurchase purchase=purchases.findByIdAndUserId(packId,userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Bustina non trovata"));
        em.lock(purchase,LockModeType.PESSIMISTIC_WRITE);
        if(!"UNOPENED".equals(purchase.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Questa bustina è già stata aperta");
        CardPack pack=packs.findById(purchase.getPackId()).orElseThrow();
        if(!basePack(pack))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Consumabili non ottenibili nella versione Base");
        PackData contents=packData(pack);
        if(contents.rarities().size()!=5)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Configurazione bustina non valida: servono 5 carte");
        List<ElderCard> selected=new ArrayList<>();
        for(String rarityName:contents.rarities()) {
            Integer rarityId=rarity.findByNameIgnoreCase(rarityName).orElseThrow().getId();
            List<ElderCard> available=new ArrayList<>(elders.findAll().stream()
                .filter(ElderCard::isActive).filter(x -> x.getRarityId().equals(rarityId)).toList());
            available.removeIf(card -> selected.stream().anyMatch(x -> x.getCardId().equals(card.getCardId())));
            if(available.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Catalogo attivo insufficiente");
            ElderCard card=available.get(random.nextInt(available.size()));
            selected.add(card);
        }
        List<CardData> won=new ArrayList<>();
        for(ElderCard card:selected) {
            CardInstance inst=instances.save(new CardInstance(userId,card.getCardId()));
            purchasedCards.save(new PurchasedCard(purchase.getId(),inst.getId()));
            won.add(catalog.get(card.getCardId()));
        }
        purchase.setOpenedAt(Instant.now());purchase.setStatus("OPENED");purchases.save(purchase);
        return won;
    }
}
