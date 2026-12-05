package com.wrinklewars;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.AuthService;
import com.wrinklewars.services.EconomyService;
import java.lang.reflect.Field;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;


/** Checks registration ownership using the persisted user returned by merge, and null initial optimistic-lock versions. */
class RegistrationPolicyVersionTest {
    @Test
    void starterPacksAndCardsUsePersistedUserId() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        RoleRepository roles = mock(RoleRepository.class);
        CardPackRepository packs = mock(CardPackRepository.class);
        PackPurchaseRepository purchases = mock(PackPurchaseRepository.class);
        ElderCardRepository elders = mock(ElderCardRepository.class);
        CardInstanceRepository instances = mock(CardInstanceRepository.class);
        DeckRepository decks = mock(DeckRepository.class);
        DeckCompositionRepository compositions = mock(DeckCompositionRepository.class);
        GameModeConfigurationRepository gameModes = mock(GameModeConfigurationRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        EconomyService economyService = mock(EconomyService.class);
        PrivacyAcceptanceRepository privacyAcceptances = mock(PrivacyAcceptanceRepository.class);

        Role role = new Role("USER", "Direttore");
        role.setId(1);
        CardPack memoriesPack = new CardPack("MEMORIES", "Pacchetto", 100, 1);
        memoriesPack.setId(2);
        when(roles.findByNameIgnoreCase("USER")).thenReturn(Optional.of(role));
        when(packs.findByName("MEMORIES")).thenReturn(Optional.of(memoriesPack));
        when(encoder.encode("password123")).thenReturn("hash-sicuro");
        var base = new GameModeConfiguration("BASE","Rissa");base.setId(5);
        when(gameModes.findByNameIgnoreCase("BASE")).thenReturn(Optional.of(base));
        java.util.List<ElderCard> starter=new java.util.ArrayList<>();
        for(int i=0;i<15;i++)starter.add(new ElderCard(i+1,(i%4)+1,1,(short)3,(short)5));
        when(elders.findAll()).thenReturn(starter);
        when(decks.saveAndFlush(any(Deck.class))).thenAnswer(call->{
            Deck deck=call.getArgument(0);deck.setId(100L);return deck;
        });
        // Simulate a merge that returns a different managed instance from saveAndFlush.
        when(users.saveAndFlush(any(UserAccount.class))).thenAnswer(call -> {
            UserAccount original = call.getArgument(0);
            UserAccount managed = new UserAccount(original.getUsername(), original.getEmail(),
                original.getPasswordHash(), original.getRoleId());
            managed.setId(42);
            return managed;
        });

        AuthService service = new AuthService(
            users, roles, packs, purchases, elders, instances, decks, compositions,
            gameModes, encoder, economyService, privacyAcceptances);
        UserAccount registered = service.register("direttore@example.org", "Direttore",
            "Mario", "Rossi", "password123", true, true, AuthService.PRIVACY_POLICY_VERSION);

        assertEquals(Integer.valueOf(42), registered.getId());
        verify(privacyAcceptances, times(1)).save(any(PrivacyAcceptance.class));
        var cap = org.mockito.ArgumentCaptor.forClass(PackPurchase.class);
        verify(purchases, times(3)).save(cap.capture());
        var instanceCaptor = org.mockito.ArgumentCaptor.forClass(CardInstance.class);
        verify(instances, times(15)).save(instanceCaptor.capture());
        assertEquals(15, instanceCaptor.getAllValues().stream().map(CardInstance::getCardId).distinct().count());
        verify(compositions,times(15)).save(any(DeckComposition.class));
        for (PackPurchase purchase : cap.getAllValues()) {
            assertEquals(Integer.valueOf(42), purchase.getUserId());
            assertEquals(Integer.valueOf(2), purchase.getPackId());
            assertEquals(Integer.valueOf(0), purchase.getCreditsSpent());
            assertEquals("UNOPENED", purchase.getStatus());
        }
    }

    @Test
    void newVersionedEntitiesStartWithNullVersion() throws ReflectiveOperationException {
        Object[] newEntities = {
            new UserAccount("Mario", "mario@example.org", "hash", 1),
            new Deck(1, "Mazzo di prova", 1),
            new CardInstance(1, 1),
            new Challenge(1, 2, 1L, 1, java.time.Instant.now().plusSeconds(3600)),
            new Trade(1, 2, java.time.Instant.now().plusSeconds(3600))
        };
        for (Object entity : newEntities) {
            Field version = entity.getClass().getDeclaredField("version");
            version.setAccessible(true);
            assertNull(version.get(entity), entity.getClass().getSimpleName() + " must have a null @Version before the first INSERT");
        }
    }
}
