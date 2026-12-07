package com.wrinklewars.services;
import com.wrinklewars.dto.CardData;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Converts persisted card catalog records into API representations.
 */
@Service
public class CatalogService {
    private final CardCatalogRepository cards;
    private final ElderCardRepository elders;
    private final ConsumableCardRepository consumableCards;
    private final FactionCatalogRepository factions;
    private final RarityCatalogRepository rarity;
    private final ConsumableCategoryRepository categories;
    private final CardTypeRepository cardTypes;
    public CatalogService(CardCatalogRepository cards, ElderCardRepository elders,
        ConsumableCardRepository consumableCards, FactionCatalogRepository factions,
        RarityCatalogRepository rarity, ConsumableCategoryRepository categories, CardTypeRepository cardTypes) {
        this.cards=cards;this.elders=elders;this.consumableCards=consumableCards;
        this.factions=factions;this.rarity=rarity;this.categories=categories;this.cardTypes=cardTypes;
    }
    public List<CardData> all() {return cards.findAll().stream().map(this::convert).toList();}
    public CardData get(Integer id) {return convert(cards.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Carta non trovata")));}
    public CardData convert(CardCatalog card) {
        String type=cardTypes.findById(card.getCardTypeId()).orElseThrow().getName();
        var a=elders.findByCardId(card.getId());
        if(a.isPresent()) {
            ElderCard elder=a.get();
            return new CardData(card.getId(),card.getName(),card.getNickname(),type,
                factions.findById(elder.getFactionId()).orElseThrow().getName(),
                rarity.findById(elder.getRarityId()).orElseThrow().getName(),
                (int)elder.getAtk(),(int)elder.getHp(),elder.getAtk()+elder.getHp(),card.getNote(),null,null,card.getImageUrl(),elder.isActive(),card.getDescription(),elder.isActive());
        }
        ConsumableCard obj=consumableCards.findByCardId(card.getId()).orElseThrow();
        return new CardData(card.getId(),card.getName(),card.getNickname(),type,null,null,null,null,null,
            card.getNote(),obj.getEffectText(),categories.findById(obj.getConsumableCategoryId()).orElseThrow().getName(),card.getImageUrl(),obj.isActive(),card.getDescription(),false);
    }
}
