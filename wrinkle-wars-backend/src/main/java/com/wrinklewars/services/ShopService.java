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
    private void catalogReadLock(){GameModeConfiguration mode=em.createQuery("select m from GameModeConfiguration m where m.name = 'BASE'",GameModeConfiguration.class).getSingleResult();em.lock(mode,LockModeType.PESSIMISTIC_READ);}
    public List<PackData> packs() {
        List<PackData> result = new ArrayList<>();
        for(String code : List.of("MEMORIES", "MEDALS", "RELICS")) {
            CardPack pack=packs.findByName(code).orElse(null);
            if(pack==null)continue;
            List<String> rarities=new ArrayList<>();
            elderContents.findAll().stream().filter(q->q.getPackId().equals(pack.getId()))
                .sorted(Comparator.comparing(q -> rarity.findById(q.getRarityId()).orElseThrow().getId()))
                .forEach(q -> {
                    String rarityName=rarity.findById(q.getRarityId()).orElseThrow().getName();
                    for(int i=0;i<q.getQuantity();i++)rarities.add(rarityName);
                });
            result.add(new PackData(code,pack.getPriceCredits(),List.copyOf(rarities)));
        }
        return result;
    }
    @Transactional
    public PurchaseResult purchase(Integer userId,String code) {
        CardPack pack=packs.findByName(code==null?"":code.toUpperCase(Locale.ROOT))
            .filter(p -> List.of("MEMORIES","MEDALS","RELICS").contains(p.getName()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,"Pacchetto non disponibile"));
        UserAccount user=users.findForUpdate(userId).orElseThrow();
        if(!user.isActive())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Account disattivato");
        if(user.getCreditBalance()<pack.getPriceCredits()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Crediti insufficienti");
        PackPurchase acquired=purchases.save(new PackPurchase(userId,pack.getId(),pack.getPriceCredits()));
        economyService.recordTransaction(user,-pack.getPriceCredits(),"PACK_PURCHASE",null,acquired.getId(),null);
        return new PurchaseResult(acquired.getId(),pack.getName(),pack.getPriceCredits(),user.getCreditBalance(),acquired.getStatus());
    }
    public List<PurchaseResult> inventory(Integer userId) {
        return purchases.findByUserIdOrderByPurchasedAtDesc(userId).stream()
            .filter(x -> "UNOPENED".equals(x.getStatus()))
            .map(x -> new PurchaseResult(x.getId(),packs.findById(x.getPackId()).orElseThrow().getName(),
                x.getCreditsSpent(),users.findById(userId).orElseThrow().getCreditBalance(),x.getStatus())).toList();
    }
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
        if(!List.of("MEMORIES","MEDALS","RELICS").contains(pack.getName()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Consumabili non ottenibili nella versione Base");
        PackData contents=packs().stream().filter(p -> p.code().equals(pack.getName()))
            .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,"Pacchetto non attivo"));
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
