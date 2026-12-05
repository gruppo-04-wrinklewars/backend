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

/** Exercises role-scoped account, credit, pack, card and publication operations against PostgreSQL. Each test rolls back its changes. */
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
    @Autowired StaticPageRepository publications;
    @Autowired com.wrinklewars.controllers.PublicContentController publicContent;
    @Autowired EntityManager em;
    @Autowired BackofficeArchiveService archive;
    @Autowired BackofficeAuditLogRepository audit;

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
    @SuppressWarnings("unchecked")
    private Map<String,Object> ownRow(UserAccount user){
        var result=archive.list("users",0,100,user.getId());
        return ((List<Map<String,Object>>)result.get("items")).stream().filter(r->user.getId().equals(r.get("id"))).findFirst().orElseThrow();
    }
    @Test void allStaffCanAdjustOwnCreditsWithLedgerAuditAndPermissionFlag(){
        for(String role:List.of("OWNER","ADMIN","DEVELOPER")){
            UserAccount user=player(role);int id=user.getId();
            assertEquals(Boolean.FALSE,ownRow(user).get("__canManage"));
            assertEquals(Boolean.TRUE,ownRow(user).get("__canAdjustCredits"));
            admin.credits(id,id,Map.of("amount",60,"reason","Accredito personale collaudo"));
            admin.credits(id,id,Map.of("amount",-10,"reason","Storno personale collaudo"));
            assertEquals(50,users.findById(id).orElseThrow().getCreditBalance());
            assertEquals(50,ledger.findByUserIdOrderByCreatedAtDesc(id).stream().mapToInt(CreditTransaction::getAmount).sum());
            assertEquals(2,audit.findAll().stream().filter(a->a.getOperatorId().equals(id)&&"users".equals(a.getTableName())&&String.valueOf(id).equals(a.getRecordId())&&"UPDATE".equals(a.getOperation())).count());
        }
    }
    @Test void allStaffCanGiftOwnActiveBasePackWithoutSpendingCredits(){
        int packId=em.createQuery("select p from CardPack p where p.name = :name",CardPack.class)
            .setParameter("name","MEMORIES").getSingleResult().getId();
        for(String role:List.of("OWNER","ADMIN","DEVELOPER")){
            UserAccount user=player(role);int id=user.getId();
            assertEquals(Boolean.FALSE,ownRow(user).get("__canManage"));
            assertEquals(Boolean.TRUE,ownRow(user).get("__canGift"));
            var before=shop.inventory(id);int balance=user.getCreditBalance();
            var previousIds=before.stream().map(p->p.id()).toList();
            admin.gift(id,id,Map.of("packId",packId,"reason","Autoregalo collaudo"));
            var after=shop.inventory(id);
            assertEquals(before.size()+1,after.size());
            var gifted=after.stream().filter(p->!previousIds.contains(p.id())).findFirst().orElseThrow();
            assertEquals("MEMORIES",gifted.pack());assertEquals("UNOPENED",gifted.status());
            assertEquals(0,gifted.price());assertEquals(balance,users.findById(id).orElseThrow().getCreditBalance());
            assertTrue(audit.findAll().stream().anyMatch(a->id==a.getOperatorId()&&"pack_purchases".equals(a.getTableName())&&String.valueOf(gifted.id()).equals(a.getRecordId())&&"CREATE".equals(a.getOperation())&&a.getDetails().contains("Autoregalo collaudo")));
        }
    }
    @Test void adminCannotGiftToAnotherAdmin(){
        UserAccount actor=player("ADMIN"),peer=player("ADMIN");
        assertEquals(HttpStatus.FORBIDDEN,assertThrows(ResponseStatusException.class,()->admin.gift(actor.getId(),peer.getId(),Map.of("packId",1,"reason","Non consentito"))).getStatusCode());
    }
    @Test void ordinaryPlayerCannotGrantOwnCreditsOrPacks(){
        UserAccount user=player("USER");int id=user.getId();
        assertEquals(Boolean.FALSE,ownRow(user).get("__canAdjustCredits"));
        assertEquals(Boolean.FALSE,ownRow(user).get("__canGift"));
        assertEquals(HttpStatus.FORBIDDEN,assertThrows(ResponseStatusException.class,()->admin.credits(id,id,Map.of("amount",10,"reason","Non consentito"))).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN,assertThrows(ResponseStatusException.class,()->admin.gift(id,id,Map.of("packId",1,"reason","Non consentito"))).getStatusCode());
    }
    @Test void staffCannotGiftInactivePackToSelf(){
        UserAccount actor=player("ADMIN");int packId=em.createQuery("select p from CardPack p where p.name = :name",CardPack.class)
            .setParameter("name","MEMORIES").getSingleResult().getId();
        admin.packEdit(actor.getId(),packId,Map.of("active",false));
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->admin.gift(actor.getId(),actor.getId(),Map.of("packId",packId,"reason","Pacchetto ritirato"))).getStatusCode());
    }
    @Test void developerCannotMakeOwnBalanceNegative(){
        UserAccount user=player("DEVELOPER");
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->admin.credits(user.getId(),user.getId(),Map.of("amount",-1,"reason","Saldo insufficiente"))).getStatusCode());
    }
    @Test void faqGroupIsPersistedAndPreservedOnContentOnlyEdit(){
        UserAccount dev=player("DEVELOPER");
        int id=id(admin.publication(dev.getId(),null,Map.of("kind","faq","title","Test categoria","content","Risposta","group","Gioco | Mazzi | Regole")));
        assertEquals("Gioco | Mazzi | Regole",publications.findById(id).orElseThrow().getMetaDescription());
        admin.publication(dev.getId(),id,Map.of("kind","faq","title","Test categoria","content","Nuova risposta"));
        assertEquals("Gioco | Mazzi | Regole",publications.findById(id).orElseThrow().getMetaDescription());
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
    @Test void retiredPackCannotBeBoughtButExistingGiftCanBeOpened() {
        UserAccount dev=player("DEVELOPER"), recipient=player("USER");
        var r=rarities.findByNameIgnoreCase("PORCELAIN").orElseThrow();String code=code();
        int packId=id(admin.createPack(dev.getId(),Map.of("name",code,"priceCredits",20,"imageUrl","https://example.org/pack.png","mode","BASE","quantities",Map.of(String.valueOf(r.getId()),5))));
        assertEquals("https://example.org/pack.png",shop.packs().stream().filter(p->code.equals(p.code())).findFirst().orElseThrow().imageUrl());
        int before=users.findById(recipient.getId()).orElseThrow().getCreditBalance();
        admin.gift(dev.getId(),recipient.getId(),Map.of("packId",packId,"reason","Premio"));
        var acquired=shop.inventory(recipient.getId()).stream().filter(p->code.equals(p.pack())).findFirst().orElseThrow();
        assertEquals(0,acquired.price());
        assertEquals(before,users.findById(recipient.getId()).orElseThrow().getCreditBalance());
        long purchase=acquired.id();
        assertTrue(em.createQuery("select a from BackofficeAuditLog a where a.tableName = 'pack_purchases' and a.recordId = :id",BackofficeAuditLog.class).setParameter("id",String.valueOf(purchase)).getResultList().stream().anyMatch(a->a.getOperatorId().equals(dev.getId())&&a.getDetails().contains("Premio")));
        admin.packEdit(dev.getId(),packId,Map.of("priceCredits",30));
        assertEquals(30,shop.packs().stream().filter(p->code.equals(p.code())).findFirst().orElseThrow().price());
        admin.packEdit(dev.getId(),packId,Map.of("active",false));
        assertTrue(shop.packs().stream().noneMatch(p->code.equals(p.code())));
        assertEquals(5,shop.open(recipient.getId(),purchase).size());
        assertThrows(ResponseStatusException.class,()->shop.purchase(recipient.getId(),code));
    }
    @Test void faqSeedAndEditablePublication() {
        UserAccount dev=player("DEVELOPER");
        assertTrue(publications.findBySlug("faq-original-1").isPresent());
        var row=admin.publication(dev.getId(),null,Map.of("kind","faq","title","Domanda test","content","Risposta test"));
        int id=id(row);admin.publication(dev.getId(),id,Map.of("kind","faq","title","Domanda test","content","Risposta modificata"));
        assertEquals("Risposta modificata",publications.findById(id).orElseThrow().getContent());
        assertTrue(publicContent.publications().stream().anyMatch(p->Objects.equals(p.get("id"),id)&&"Risposta modificata".equals(p.get("content"))));
        admin.withdrawPublication(dev.getId(),id);assertTrue(publications.findById(id).isEmpty());
        assertTrue(publicContent.publications().stream().noneMatch(p->Objects.equals(p.get("id"),id)));
        int announcement=id(admin.publication(dev.getId(),null,Map.of("kind","annuncio","title","Annuncio test","content","Novità test")));
        assertTrue(publicContent.publications().stream().anyMatch(p->Objects.equals(p.get("id"),announcement)&&"annuncio".equals(p.get("kind"))));
        admin.withdrawPublication(dev.getId(),announcement);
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
