package com.wrinklewars;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real HTTP, authorization and card-availability regression on disposable PostgreSQL. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class TradableCardsHttpPostgresTest {
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired SocialService social;
    @Autowired GameService game;
    @Autowired UserAccountRepository users;
    @Autowired CardInstanceRepository instances;
    @Autowired CardCatalogRepository catalog;
    @Autowired DeckRepository decks;
    @Autowired DeckCompositionRepository compositions;
    @Autowired ChallengeCardSnapshotRepository snapshots;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(){String k="be90_"+UUID.randomUUID().toString().replace("-","");return auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private String path(int id){return "/api/users/"+id+"/tradable-cards";}
    private int unused(UserAccount u){var owned=instances.findByUserId(u.getId()).stream().map(CardInstance::getCardId).collect(java.util.stream.Collectors.toSet());return catalog.findAll().stream().map(CardCatalog::getId).filter(id->!owned.contains(id)).min(Integer::compareTo).orElseThrow();}
    private CardInstance copy(UserAccount u,int model){return instances.saveAndFlush(new CardInstance(u.getId(),model));}
    private Deck deck(UserAccount u){return decks.findByUserIdOrderByUpdatedAtDesc(u.getId()).getFirst();}
    @Test void otherPlayerSeesOnlyModelAndQuantityEvenForSingleCopy() throws Exception {
        var viewer=player();var target=player();int model=unused(target);copy(target,model);
        mvc.perform(get(path(target.getId())).session(session(viewer))).andExpect(status().isOk())
            .andExpect(jsonPath("$",org.hamcrest.Matchers.hasSize(1)))
            .andExpect(jsonPath("$[0]",org.hamcrest.Matchers.aMapWithSize(2)))
            .andExpect(jsonPath("$[0].cardId").value(model)).andExpect(jsonPath("$[0].quantity").value(1))
            .andExpect(jsonPath("$[0].instanceId").doesNotExist());
    }
    @Test void ownerReceivesAnEligiblePhysicalCopy() throws Exception {
        var target=player();int model=unused(target);var eligible=copy(target,model);var locked=copy(target,model);locked.setStatus("LOCKED_TRADE");instances.saveAndFlush(locked);
        mvc.perform(get(path(target.getId())).session(session(target))).andExpect(status().isOk())
            .andExpect(jsonPath("$",org.hamcrest.Matchers.hasSize(1)))
            .andExpect(jsonPath("$[0]",org.hamcrest.Matchers.aMapWithSize(3)))
            .andExpect(jsonPath("$[0].cardId").value(model)).andExpect(jsonPath("$[0].quantity").value(1))
            .andExpect(jsonPath("$[0].instanceId").value(eligible.getId().intValue()));
    }
    @Test void anonymousAndRevokedSessionsAreUnauthorized() throws Exception {
        var viewer=player();var target=player();var revoked=session(viewer);revoked.setAttribute(SessionIdentityService.STAMP,"invalid");
        mvc.perform(get(path(target.getId()))).andExpect(status().isUnauthorized());
        mvc.perform(get(path(target.getId())).session(revoked)).andExpect(status().isUnauthorized());
    }
    @Test void inactiveViewerIsForbidden() throws Exception {
        var viewer=player();var target=player();var s=session(viewer);viewer.setActive(false);viewer.setDeactivatedAt(Instant.now());users.saveAndFlush(viewer);
        mvc.perform(get(path(target.getId())).session(s)).andExpect(status().isForbidden());
    }
    @Test void deletedOrSetupViewerIsForbidden() throws Exception {
        var viewer=player();var target=player();viewer.setDeletedAt(Instant.now());users.saveAndFlush(viewer);
        mvc.perform(get(path(target.getId())).session(session(viewer))).andExpect(status().isForbidden());
        var setup=player();setup.setStaffSetupRequired(true);users.saveAndFlush(setup);
        mvc.perform(get(path(target.getId())).session(session(setup))).andExpect(status().isForbidden());
    }
    @Test void unavailableTargetsAreNotFound() throws Exception {
        var viewer=player();var target=player();var s=session(viewer);
        mvc.perform(get(path(Integer.MAX_VALUE)).session(s)).andExpect(status().isNotFound());
        target.setStaffSetupRequired(true);users.saveAndFlush(target);
        mvc.perform(get(path(target.getId())).session(s)).andExpect(status().isNotFound());
        target.setStaffSetupRequired(false);target.setDeletedAt(Instant.now());users.saveAndFlush(target);
        mvc.perform(get(path(target.getId())).session(s)).andExpect(status().isNotFound());
        target.setDeletedAt(null);target.setActive(false);target.setDeactivatedAt(Instant.now());users.saveAndFlush(target);
        mvc.perform(get(path(target.getId())).session(s)).andExpect(status().isNotFound());
    }
    @Test void starterCardsNeededBySavedDeckYieldEmptyList() throws Exception {
        var viewer=player();var target=player();
        mvc.perform(get(path(target.getId())).session(session(viewer))).andExpect(status().isOk()).andExpect(jsonPath("$",org.hamcrest.Matchers.hasSize(0)));
    }
    @Test void tradeLocksAndLargestSavedDeckRequirementReduceQuantity() throws Exception {
        var viewer=player();var target=player();int model=instances.findByUserId(target.getId()).getFirst().getCardId();
        copy(target,model);copy(target,model);var locked=copy(target,model);locked.setStatus("LOCKED_TRADE");instances.saveAndFlush(locked);
        // A second saved deck requires two copies; the maximum requirement is two, not the sum of both decks.
        var starter=deck(target);var second=decks.saveAndFlush(new Deck(target.getId(),"BE90 fixture",starter.getGameModeId()));
        compositions.saveAndFlush(new DeckComposition(second.getId(),model,(short)2));
        mvc.perform(get(path(target.getId())).session(session(viewer))).andExpect(status().isOk())
            .andExpect(jsonPath("$",org.hamcrest.Matchers.hasSize(1))).andExpect(jsonPath("$[0].cardId").value(model)).andExpect(jsonPath("$[0].quantity").value(1));
    }
    @Test void pendingChallengeDoesNotExcludeItsSnapshotButActiveBattleDoes() throws Exception {
        var sender=player();var receiver=player();var starter=deck(sender);
        var challenge=social.sendChallenge(sender.getId(),receiver.getId(),starter.getId());
        var snapshot=snapshots.findByChallengeIdOrderBySequence(challenge.id()).getFirst();
        int model=snapshot.getCardId();long reserved=snapshot.getCardInstanceId();var spare=copy(sender,model);
        // A pending challenge retains its snapshot even when its original saved deck is deleted.
        game.delete(sender.getId(),starter.getId());
        mvc.perform(get(path(sender.getId())).session(session(receiver))).andExpect(status().isOk())
            .andExpect(jsonPath("$",org.hamcrest.Matchers.hasSize(15)))
            .andExpect(jsonPath("$[?(@.cardId == "+model+")].quantity",org.hamcrest.Matchers.contains(2)));
        social.acceptChallenge(receiver.getId(),challenge.id(),deck(receiver).getId());
        assertTrue(game.fightingCopies(sender.getId()).contains(reserved));
        mvc.perform(get(path(sender.getId())).session(session(receiver))).andExpect(status().isOk())
            .andExpect(jsonPath("$",org.hamcrest.Matchers.hasSize(1))).andExpect(jsonPath("$[0].quantity").value(1));
        mvc.perform(get(path(sender.getId())).session(session(sender))).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].instanceId").value(spare.getId().intValue()));
    }
    @Test void generatedOpenApiIncludesAvailabilityContract() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['/api/users/{id}/tradable-cards'].get.responses['200']").exists())
            .andExpect(jsonPath("$.paths['/api/users/{id}/tradable-cards'].get.responses['401']").exists())
            .andExpect(jsonPath("$.paths['/api/users/{id}/tradable-cards'].get.responses['403']").exists())
            .andExpect(jsonPath("$.paths['/api/users/{id}/tradable-cards'].get.responses['404']").exists())
            .andExpect(jsonPath("$.components.schemas.TradableCardResponse.properties",org.hamcrest.Matchers.aMapWithSize(3)))
            .andExpect(jsonPath("$.components.schemas.TradableCardResponse.properties.cardId").exists())
            .andExpect(jsonPath("$.components.schemas.TradableCardResponse.properties.quantity").exists())
            .andExpect(jsonPath("$.components.schemas.TradableCardResponse.properties.instanceId").exists());
    }
}
