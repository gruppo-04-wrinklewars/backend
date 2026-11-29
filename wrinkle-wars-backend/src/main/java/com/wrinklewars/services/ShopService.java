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
}
