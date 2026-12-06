package com.wrinklewars;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.*;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real HTTP, database integrity, controlled legacy upgrade and privacy for direct trades. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class DirectTradeHttpPostgresTest {
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired SocialService social;
    @Autowired GameService game;
    @Autowired AccountService accounts;
    @Autowired UserAccountRepository users;
    @Autowired CardInstanceRepository cards;
    @Autowired CardCatalogRepository catalog;
    @Autowired DeckRepository decks;
    @Autowired DeckCompositionRepository compositions;
    @Autowired ChallengeCardSnapshotRepository snapshots;
    @Autowired TradeRepository trades;
    @Autowired RequestedTradeCardRepository requests;
    @Autowired OfferedTradeCardRepository offers;
    @Autowired AcceptedTradeCardRepository accepted;
    @Autowired CardTransferRepository transfers;
    @Autowired NotificationService notifications;
    @Autowired StaticPageRepository pages;
    @Autowired @Qualifier("tradeFaqUpdate") CommandLineRunner faqUpdate;
    @Autowired @Qualifier("legacyTradeUpgrade") CommandLineRunner legacyUpgrade;
    @Autowired EntityManager em;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(){String k="be95_"+UUID.randomUUID().toString().replace("-","");return auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private int unused(UserAccount u){var owned=cards.findByUserId(u.getId()).stream().map(CardInstance::getCardId).collect(java.util.stream.Collectors.toSet());return catalog.findAll().stream().map(CardCatalog::getId).filter(id->!owned.contains(id)).min(Integer::compareTo).orElseThrow();}
    private CardInstance spare(UserAccount u){return cards.saveAndFlush(new CardInstance(u.getId(),unused(u)));}
    private CardInstance copy(UserAccount u,int model){return cards.saveAndFlush(new CardInstance(u.getId(),model));}
    private Deck deck(UserAccount u){return decks.findByUserIdOrderByUpdatedAtDesc(u.getId()).getFirst();}
    private String payload(UserAccount b,CardInstance a,int requested){return "{\"recipientId\":"+b.getId()+",\"offeredCardId\":"+a.getId()+",\"requestedCardId\":"+requested+"}";}
    private String path(long id){return "/api/trades/"+id;}
    private long countTransfers(long id){return transfers.findAll().stream().filter(t->Objects.equals(id,t.getTradeId())).count();}
    private long notices(UserAccount u,NotificationType type,long id){return notifications.list(u.getId(),0,100,false).items().stream().filter(n->n.type()==type&&Objects.equals(id,n.tradeId())).count();}
    private long pending(UserAccount a,UserAccount b,CardInstance first,CardInstance second){return social.sendTrade(a.getId(),b.getId(),first.getId(),second.getCardId()).id();}
    @Test void httpProposalPrivacyAndRecipientConsentTransferExactlyTwoCopies() throws Exception {
        var a=player();var b=player();var first=spare(a);var second=spare(b);var sa=session(a);var sb=session(b);
        mvc.perform(post("/api/trades").session(sa).with(csrf()).contentType("application/json").content(payload(b,first,second.getCardId())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(jsonPath("$.offeredCardId").value(first.getId().intValue())).andExpect(jsonPath("$.requestedCardId").value(second.getCardId()))
            .andExpect(jsonPath("$.offeredModelId").value(first.getCardId())).andExpect(jsonPath("$.createdAt").exists());
        var t=trades.findBySenderIdAndStatus(a.getId(),"PENDING").getFirst();long id=t.getId();
        assertTrue(Math.abs(java.time.Duration.between(t.getCreatedAt(),t.getExpiresAt()).toMillis()-72L*3600000)<1000);
        assertEquals(1,requests.findByTradeId(id).size());assertEquals((short)1,requests.findByTradeId(id).getFirst().getQuantity());
        assertEquals(second.getCardId(),requests.findByTradeId(id).getFirst().getCardId());assertTrue(accepted.findByTradeId(id).isEmpty());
        assertEquals("LOCKED_TRADE",cards.findById(first.getId()).orElseThrow().getStatus());assertEquals("AVAILABLE",cards.findById(second.getId()).orElseThrow().getStatus());
        assertEquals(0,countTransfers(id));
        mvc.perform(get(path(id)).session(sb)).andExpect(status().isOk()).andExpect(jsonPath("$.offeredCardId").value(nullValue())).andExpect(jsonPath("$.counterOfferedCardId").value(nullValue()));
        mvc.perform(get("/api/trades").session(sb)).andExpect(status().isOk()).andExpect(jsonPath("$[0].offeredCardId").value(nullValue()));
        mvc.perform(post(path(id)+"/accept").session(sb).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTED"))
            .andExpect(jsonPath("$.completedAt").exists()).andExpect(jsonPath("$.counterOfferedModelId").value(nullValue()));
        em.flush();em.clear();
        assertEquals(b.getId(),cards.findById(first.getId()).orElseThrow().getUserId());assertEquals(a.getId(),cards.findById(second.getId()).orElseThrow().getUserId());
        assertEquals(second.getId(),accepted.findByTradeId(id).getFirst().getCardInstanceId());assertEquals(2,countTransfers(id));
        assertEquals(1,notices(b,NotificationType.TRADE_RECEIVED,id));assertEquals(1,notices(a,NotificationType.TRADE_ACCEPTED,id));assertEquals(1,notices(b,NotificationType.TRADE_ACCEPTED,id));
        assertEquals(0,notices(a,NotificationType.TRADE_COUNTER_OFFERED,id));assertEquals(0,users.findById(a.getId()).orElseThrow().getCreditBalance());
    }
    @Test void incompleteInvalidAndUnauthenticatedRequestsDoNotCreateTrades() throws Exception {
        var a=player();var b=player();var first=spare(a);var second=spare(b);var sa=session(a);
        String incomplete="{\"recipientId\":"+b.getId()+",\"offeredCardId\":"+first.getId()+"}";
        mvc.perform(post("/api/trades").session(sa).with(csrf()).contentType("application/json").content(incomplete)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/trades").session(sa).with(csrf()).contentType("application/json").content(payload(b,first,-1))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/trades").with(csrf()).contentType("application/json").content(payload(b,first,second.getCardId()))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/trades").session(sa).contentType("application/json").content(payload(b,first,second.getCardId()))).andExpect(status().isForbidden());
        assertTrue(trades.findBySenderIdAndStatus(a.getId(),"PENDING").isEmpty());assertEquals("AVAILABLE",first.getStatus());
    }
    @Test void actorAuthorizationAndParticipantPrivacy() throws Exception {
        var a=player();var b=player();var outsider=player();var first=spare(a);var second=spare(b);long id=pending(a,b,first,second);
        mvc.perform(post(path(id)+"/accept").session(session(a)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(path(id)+"/accept").session(session(outsider)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(path(id)+"/reject").session(session(a)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(path(id)+"/cancel").session(session(b)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get(path(id)).session(session(outsider))).andExpect(status().isForbidden());
        mvc.perform(post(path(id)+"/counter").session(session(b)).with(csrf()).contentType("application/json").content("{}")).andExpect(status().isNotFound());
        mvc.perform(get("/api/trades").session(session(outsider))).andExpect(status().isOk()).andExpect(jsonPath("$",org.hamcrest.Matchers.hasSize(0)));
        assertEquals("PENDING",trades.findById(id).orElseThrow().getStatus());assertEquals(0,countTransfers(id));
    }
    @Test void rejectIsRecipientOnlyAndIdempotent() throws Exception {
        var a=player();var b=player();var first=spare(a);var second=spare(b);long id=pending(a,b,first,second);
        for(int i=0;i<2;i++)mvc.perform(post(path(id)+"/reject").session(session(b)).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DECLINED"));
        assertEquals("AVAILABLE",cards.findById(first.getId()).orElseThrow().getStatus());assertEquals("AVAILABLE",second.getStatus());assertEquals(0,countTransfers(id));assertEquals(1,notices(a,NotificationType.TRADE_DECLINED,id));
    }
    @Test void cancelIsSenderOnlyAndIdempotent() throws Exception {
        var a=player();var b=player();var first=spare(a);var second=spare(b);long id=pending(a,b,first,second);
        for(int i=0;i<2;i++)mvc.perform(post(path(id)+"/cancel").session(session(a)).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        assertEquals("AVAILABLE",cards.findById(first.getId()).orElseThrow().getStatus());assertEquals(0,countTransfers(id));assertEquals(1,notices(b,NotificationType.TRADE_CANCELLED,id));
    }
    @Test void sendRejectsMissingUnavailableForeignAndSelfCards() throws Exception {
        var a=player();var b=player();var first=spare(a);var second=spare(b);var sa=session(a);
        second.setStatus("LOCKED_TRADE");cards.saveAndFlush(second);
        mvc.perform(post("/api/trades").session(sa).with(csrf()).contentType("application/json").content(payload(b,first,second.getCardId()))).andExpect(status().isConflict());
        mvc.perform(post("/api/trades").session(sa).with(csrf()).contentType("application/json").content(payload(b,first,Integer.MAX_VALUE))).andExpect(status().isConflict());
        mvc.perform(post("/api/trades").session(sa).with(csrf()).contentType("application/json").content(payload(b,second,second.getCardId()))).andExpect(status().isConflict());
        mvc.perform(post("/api/trades").session(sa).with(csrf()).contentType("application/json").content(payload(a,first,first.getCardId()))).andExpect(status().isConflict());
        assertTrue(trades.findBySenderIdAndStatus(a.getId(),"PENDING").isEmpty());assertEquals("AVAILABLE",cards.findById(first.getId()).orElseThrow().getStatus());
    }
    @Test void oneOutgoingProposalAndUnavailableAtAcceptanceRemainAtomic() throws Exception {
        var a=player();var b=player();var first=spare(a);var second=spare(b);long id=pending(a,b,first,second);
        var extra=copy(a,first.getCardId());
        mvc.perform(post("/api/trades").session(session(a)).with(csrf()).contentType("application/json").content(payload(b,extra,second.getCardId()))).andExpect(status().isConflict());
        // Simulate another legitimate reservation, leaving no copy of this unused model free.
        second.setStatus("LOCKED_TRADE");cards.saveAndFlush(second);
        mvc.perform(post(path(id)+"/accept").session(session(b)).with(csrf())).andExpect(status().isConflict());
        assertEquals("PENDING",trades.findById(id).orElseThrow().getStatus());assertEquals(0,countTransfers(id));assertTrue(accepted.findByTradeId(id).isEmpty());
        assertEquals(a.getId(),cards.findById(first.getId()).orElseThrow().getUserId());assertEquals("LOCKED_TRADE",first.getStatus());assertEquals(b.getId(),second.getUserId());
        mvc.perform(post(path(id)+"/reject").session(session(b)).with(csrf())).andExpect(status().isOk());assertEquals("AVAILABLE",first.getStatus());
    }
    @Test void newSavedDeckMayMakeRequestedCopyUnavailable() throws Exception {
        var a=player();var b=player();var first=spare(a);var second=spare(b);long id=pending(a,b,first,second);
        var additional=decks.saveAndFlush(new Deck(b.getId(),"BE95 fixture",deck(b).getGameModeId()));compositions.saveAndFlush(new DeckComposition(additional.getId(),second.getCardId(),(short)1));
        mvc.perform(post(path(id)+"/accept").session(session(b)).with(csrf())).andExpect(status().isConflict());assertEquals(0,countTransfers(id));assertEquals("PENDING",trades.findById(id).orElseThrow().getStatus());
    }
    @Test void activeBattleMayMakeRequestedCopyUnavailable() throws Exception {
        var a=player();var b=player();var c=player();var first=spare(a);var starter=deck(b);
        long challenge=social.sendChallenge(b.getId(),c.getId(),starter.getId()).id();var snap=snapshots.findByChallengeIdOrderBySequence(challenge).getFirst();
        game.delete(b.getId(),starter.getId());long id=social.sendTrade(a.getId(),b.getId(),first.getId(),snap.getCardId()).id();
        social.acceptChallenge(c.getId(),challenge,deck(c).getId());assertTrue(game.fightingCopies(b.getId()).contains(snap.getCardInstanceId()));
        mvc.perform(post(path(id)+"/accept").session(session(b)).with(csrf())).andExpect(status().isConflict());assertEquals(0,countTransfers(id));assertEquals("PENDING",trades.findById(id).orElseThrow().getStatus());
    }
    @Test void deactivatedSenderCannotTransferAndNicknameRemains() throws Exception {
        var a=player();var b=player();var first=spare(a);var second=spare(b);long id=pending(a,b,first,second);String nick=a.getUsername();
        accounts.deactivate(a);
        mvc.perform(post(path(id)+"/accept").session(session(b)).with(csrf())).andExpect(status().isConflict());
        mvc.perform(get(path(id)).session(session(b))).andExpect(status().isOk()).andExpect(jsonPath("$.senderName").value(nick));
        assertEquals(0,countTransfers(id));assertEquals("PENDING",trades.findById(id).orElseThrow().getStatus());
    }
    @Test void expirationReleasesOfferAndNotifiesOnce() {
        var a=player();var b=player();var first=spare(a);var second=spare(b);long id=pending(a,b,first,second);var t=trades.findById(id).orElseThrow();
        t.setCreatedAt(Instant.now().minusSeconds(300));t.setExpiresAt(Instant.now().minusSeconds(60));trades.saveAndFlush(t);
        social.expire();social.expire();assertEquals("EXPIRED",trades.findById(id).orElseThrow().getStatus());assertEquals("AVAILABLE",first.getStatus());assertEquals("AVAILABLE",second.getStatus());
        assertEquals(0,countTransfers(id));assertEquals(1,notices(a,NotificationType.TRADE_EXPIRED,id));assertEquals(1,notices(b,NotificationType.TRADE_EXPIRED,id));
    }
    private Trade legacy(UserAccount a,UserAccount b,CardInstance first,CardInstance second,String status) {
        var t=new Trade(a.getId(),b.getId(),Instant.now().plusSeconds(3600));t.setStatus(status);t=trades.saveAndFlush(t);
        first.setStatus("PENDING".equals(status)?"LOCKED_TRADE":"AVAILABLE");cards.saveAndFlush(first);offers.saveAndFlush(new OfferedTradeCard(t.getId(),first.getId()));
        if(second!=null){second.setStatus("PENDING".equals(status)?"LOCKED_TRADE":"AVAILABLE");cards.saveAndFlush(second);var row=new AcceptedTradeCard();row.setTradeId(t.getId());row.setCardInstanceId(second.getId());accepted.saveAndFlush(row);}return t;
    }
    @Test void explicitLegacyUpgradeCancelsOnlyOpenOldProposalsAndIsIdempotent() throws Exception {
        var a=player();var b=player();var c=player();var d=player();var e=player();var f=player();var first=spare(a);var second=spare(b);var third=spare(c);var fourth=spare(d);var fifth=spare(e);var sixth=spare(f);
        long old=legacy(a,b,first,second,"PENDING").getId();long noCounter=legacy(c,d,third,null,"PENDING").getId();long closed=legacy(e,f,fifth,sixth,"DECLINED").getId();
        var g=player();var h=player();var seventh=spare(g);var eighth=spare(h);long direct=pending(g,h,seventh,eighth);
        legacyUpgrade.run();assertEquals("PENDING",trades.findById(old).orElseThrow().getStatus());
        var enabled=new com.wrinklewars.config.TradeUpgradeConfiguration().legacyTradeUpgrade(social,true);
        enabled.run();enabled.run();assertEquals(0,social.cancelLegacyPendingTrades());em.flush();em.clear();
        assertEquals("CANCELLED",trades.findById(old).orElseThrow().getStatus());assertEquals("CANCELLED",trades.findById(noCounter).orElseThrow().getStatus());assertEquals("DECLINED",trades.findById(closed).orElseThrow().getStatus());assertEquals("PENDING",trades.findById(direct).orElseThrow().getStatus());
        for(long copyId:List.of(first.getId(),second.getId(),third.getId()))assertEquals("AVAILABLE",cards.findById(copyId).orElseThrow().getStatus());
        assertEquals("LOCKED_TRADE",cards.findById(seventh.getId()).orElseThrow().getStatus());assertEquals(1,accepted.findByTradeId(old).size());assertEquals(1,accepted.findByTradeId(closed).size());assertEquals(0,countTransfers(old));
        assertEquals(1,notices(a,NotificationType.TRADE_CANCELLED,old));assertEquals(1,notices(b,NotificationType.TRADE_CANCELLED,old));
        assertEquals(1,notices(c,NotificationType.TRADE_CANCELLED,noCounter));
    }
    @Test void openApiRemovesCounterAndRequiresCompleteProposal() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['/api/trades/{id}/counter']").doesNotExist())
            .andExpect(jsonPath("$.paths['/api/trades/{id}/accept'].post").exists())
            .andExpect(jsonPath("$.components.schemas.TradeRequest.properties",org.hamcrest.Matchers.aMapWithSize(3)))
            .andExpect(jsonPath("$.components.schemas.TradeRequest.required",org.hamcrest.Matchers.containsInAnyOrder("recipientId","offeredCardId","requestedCardId")))
            .andExpect(jsonPath("$.components.schemas.TradeResponse.properties.createdAt").exists());
    }
    @Test void tradeFaqUpgradePreservesStaffEditsWithdrawalsAndSeedSize() throws Exception {
        final String marker="ww-faq-be95-trades";assertTrue(pages.findBySlug(marker).isPresent());
        assertEquals(228,pages.publicAt(Instant.now()).stream().filter(p->p.getSlug().startsWith("faq-")).count());
        var old=pages.findBySlug("faq-original-172").orElseThrow();String current=old.getContent(),group=old.getMetaDescription();assertTrue(current.contains("modello"));
        old.setContent("Apri Scambi, cerca un destinatario e scegli una carta che possiedi e puoi offrire.");old.setMetaDescription("Scambi e controproposte | Avviare uno scambio | Invio");old.setUpdatedAt(old.getCreatedAt());pages.save(old);
        var edited=pages.findBySlug("faq-original-173").orElseThrow();edited.setContent("Staff fixture");edited.setUpdatedAt(Instant.now());pages.save(edited);
        pages.delete(pages.findBySlug("faq-original-174").orElseThrow());pages.delete(pages.findBySlug(marker).orElseThrow());pages.flush();
        faqUpdate.run();pages.flush();em.clear();assertEquals(current,pages.findBySlug("faq-original-172").orElseThrow().getContent());assertEquals(group,pages.findBySlug("faq-original-172").orElseThrow().getMetaDescription());
        assertEquals("Staff fixture",pages.findBySlug("faq-original-173").orElseThrow().getContent());assertTrue(pages.findBySlug("faq-original-174").isEmpty());
        Instant updated=pages.findBySlug("faq-original-172").orElseThrow().getUpdatedAt();faqUpdate.run();pages.flush();em.clear();assertEquals(updated,pages.findBySlug("faq-original-172").orElseThrow().getUpdatedAt());
    }
}
