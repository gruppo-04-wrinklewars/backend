package com.wrinklewars;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

/** Real PostgreSQL, rollback after each test; never enable on the game database. */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST", matches="true")
@Transactional
class BackofficeManagementPostgresTest {
    @Autowired AuthService auth;
    @Autowired BackofficeManagementService admin;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired RarityCatalogRepository rarities;
    @Autowired FactionCatalogRepository factions;
    @Autowired CreditTransactionRepository ledger;
    @Autowired CardCatalogRepository cards;
    @Autowired CatalogService catalog;
    @Autowired ShopService shop;
    @Autowired GameService game;
    @Autowired EntityManager em;

    private UserAccount player(String role) {
        String key="v822_"+UUID.randomUUID().toString().replace("-", "");
        UserAccount user=auth.register(key+"@example.org",key,"Test","Player","LocalTest123!",true,true,AuthService.PRIVACY_POLICY_VERSION);
        user.setRoleId(roleId(role)); return users.saveAndFlush(user);
    }
    private int roleId(String name){return roles.findByNameIgnoreCase(name).orElseThrow().getId();}
    private int id(Map<String,Object> value){return ((Number)value.get("id")).intValue();}
    private String code(){return "TEST_"+UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);}

    @Test void ownerCanDeactivateReactivateAndChangeLowerRole() {
        UserAccount owner=player("OWNER"), target=player("ADMIN");
        admin.accountState(owner.getId(),target.getId(),Map.of("active",false));
        assertFalse(users.findById(target.getId()).orElseThrow().isActive());
        admin.accountState(owner.getId(),target.getId(),Map.of("active",true));
        assertTrue(users.findById(target.getId()).orElseThrow().isActive());
        admin.role(owner.getId(),target.getId(),Map.of("roleId",roleId("DEVELOPER")));
        assertEquals(roleId("DEVELOPER"),users.findById(target.getId()).orElseThrow().getRoleId());
    }
    @Test void adminMayDeleteDeveloper() {
        UserAccount actor=player("ADMIN"), target=player("DEVELOPER");
        Integer id=target.getId();admin.deleteAccount(actor.getId(),id);
        assertTrue(users.findById(id).isEmpty());
    }
    @Test void developerCannotChangePlayerRole() {
        UserAccount dev=player("DEVELOPER"), target=player("USER");
        assertEquals(HttpStatus.FORBIDDEN,assertThrows(ResponseStatusException.class,
            ()->admin.role(dev.getId(),target.getId(),Map.of("roleId",roleId("DEVELOPER")))).getStatusCode());
    }
    @Test void creditAdjustmentsWriteLedgerAndReason() {
        UserAccount dev=player("DEVELOPER"), target=player("USER");
        admin.credits(dev.getId(),target.getId(),Map.of("amount",50,"reason","Premio collaudo"));
        admin.credits(dev.getId(),target.getId(),Map.of("amount",-10,"reason","Correzione collaudo"));
        assertEquals(40,users.findById(target.getId()).orElseThrow().getCreditBalance());
        var entries=ledger.findByUserIdOrderByCreatedAtDesc(target.getId());
        assertEquals(40,entries.stream().mapToInt(CreditTransaction::getAmount).sum());
        assertTrue(entries.stream().anyMatch(x->"Correzione collaudo".equals(x.getDescription())));
    }
    @Test void cardCreateRetireAndReactivatePreserveCatalogIdentity() {
        UserAccount dev=player("DEVELOPER");
        var r=rarities.findByNameIgnoreCase("DIAMOND").orElseThrow();
        var faction=factions.findAll().getFirst();
        String url="https://example.org/card.png";
        var row=admin.createCard(dev.getId(),"elder_cards",Map.of("name",code(),"imageUrl",url,"rarityId",r.getId(),"factionId",faction.getId(),"atk",r.getAtkMax(),"hp",r.getHpMax()));
        int subtype=id(row), cardId=((Number)row.get("cardId")).intValue();
        assertEquals(url,catalog.get(cardId).imageUrl());assertTrue(catalog.get(cardId).active());
        admin.cardEdit(dev.getId(),"elder_cards",subtype,Map.of("active",false));
        assertFalse(catalog.get(cardId).active());assertTrue(cards.existsById(cardId));
        admin.cardEdit(dev.getId(),"elder_cards",subtype,Map.of("active",true));assertTrue(catalog.get(cardId).active());
    }
    @Test void retiredElderIsNeverExtractedFromExistingPacks() {
        UserAccount dev=player("DEVELOPER"), recipient=player("USER");
        var r=rarities.findByNameIgnoreCase("PORCELAIN").orElseThrow();
        var faction=factions.findAll().getFirst();
        var row=admin.createCard(dev.getId(),"elder_cards",Map.of("name",code(),"imageUrl","https://example.org/card.png","rarityId",r.getId(),"factionId",faction.getId(),"atk",r.getAtkMax(),"hp",r.getHpMax()));
        int subtype=id(row), cardId=((Number)row.get("cardId")).intValue();
        admin.cardEdit(dev.getId(),"elder_cards",subtype,Map.of("active",false));
        for (var pack:shop.inventory(recipient.getId())) {
            var opened=shop.open(recipient.getId(),pack.id());
            assertEquals(5,opened.size());
            assertTrue(opened.stream().noneMatch(c->c.id()==cardId));
        }
        assertFalse(catalog.get(cardId).active());
        assertTrue(((java.util.List<?>)game.validate(recipient.getId(),java.util.List.of((long)cardId)).get("errors")).contains("Carta non combattente o inesistente: "+cardId));
    }
}
