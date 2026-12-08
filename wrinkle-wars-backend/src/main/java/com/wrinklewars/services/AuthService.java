package com.wrinklewars.services;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import java.time.*;
import java.util.Locale;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Manages registration, authentication, starter resources, daily login rewards and staff activation.
 */
@Service
public class AuthService {
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;
    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final CardPackRepository packs;
    private final PackPurchaseRepository purchases;
    private final ElderCardRepository elders;
    private final CardInstanceRepository instances;
    private final DeckRepository decks;
    private final DeckCompositionRepository compositions;
    private final GameModeConfigurationRepository gameModes;
    private final PasswordEncoder encoder;
    private final EconomyService economyService;
    private final RememberMeTokenRepository rememberedTokens;
    public AuthService(UserAccountRepository users,RoleRepository roles,
        CardPackRepository packs,PackPurchaseRepository purchases,
        ElderCardRepository elders,CardInstanceRepository instances,
        DeckRepository decks,DeckCompositionRepository compositions,
        GameModeConfigurationRepository gameModes,
        PasswordEncoder encoder,EconomyService economyService,RememberMeTokenRepository rememberedTokens) {
        this.users=users;this.roles=roles;this.packs=packs;
        this.purchases=purchases;this.elders=elders;this.instances=instances;
        this.decks=decks;this.compositions=compositions;this.gameModes=gameModes;
        this.encoder=encoder;this.economyService=economyService;this.rememberedTokens=rememberedTokens;
    }
    /**
     * Validates account data, creates the user and allocates starter resources in one transaction.
     */
    @Transactional
    public UserAccount register(String email,String username,String name,String surname,String password) {
        String mail=email==null?"":email.trim().toLowerCase(Locale.ROOT);
        String nick=username==null?"":username.trim();
        if(!mail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")||nick.length()<2||nick.length()>50||
            mail.length()>254||(name!=null&&name.length()>80)||(surname!=null&&surname.length()>80)||
            !PasswordPolicy.valid(password,8)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Dati registrazione non validi");
        if(users.existsByEmailIgnoreCase(mail)||users.existsByUsernameIgnoreCase(nick))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Email o nickname già utilizzati");
        int roleId=roles.findByNameIgnoreCase("USER").orElseThrow().getId();
        UserAccount user=new UserAccount(nick,mail,encoder.encode(password),roleId);
        user.setName(name); user.setSurname(surname);
        user.setDailyStreak(1);user.setLastLoginAt(Instant.now());
        user = users.saveAndFlush(user);
        initializeStarter(user);
        return user;
    }
    /**
     * Assigns free starter packs and an initial deck from eligible catalog cards.
     */
    private void initializeStarter(UserAccount user) {
        if(em!=null)em.lock(gameModes.findByNameIgnoreCase("BASE").orElseThrow(),jakarta.persistence.LockModeType.PESSIMISTIC_READ);
        int memoriesPackId=packs.findByName("MEMORIES").orElseThrow().getId();
        for(int i=0;i<3;i++) purchases.save(new PackPurchase(user.getId(),memoriesPackId,0));
        List<ElderCard> starter=elders.findAll().stream().filter(ElderCard::isActive)
            .sorted(java.util.Comparator.comparingInt(ElderCard::getWeight)
                .thenComparing(ElderCard::getCardId)).limit(15).toList();
        if(starter.size()!=15) throw new IllegalStateException("Il catalogo non contiene 15 anziani");
        Integer base=gameModes.findByNameIgnoreCase("BASE").orElseThrow().getId();
        Deck deck=decks.saveAndFlush(new Deck(user.getId(),"Starter del Tramonto",base));
        for(ElderCard card:starter) {
            instances.save(new CardInstance(user.getId(),card.getCardId()));
            compositions.save(new DeckComposition(deck.getId(),card.getCardId(),(short)1));
        }
        user.setGameInitialized(true);users.save(user);
    }
    /**
     * Initializes missing gameplay resources for staff without duplicating existing starter allocations.
     */
    @Transactional
    public void initializeStaffResources() {
        for(UserAccount candidate:users.findAll()) {
            if(candidate.isDeleted()||!roles.findById(candidate.getRoleId())
                .map(r -> java.util.Set.of("OWNER","ADMIN","DEVELOPER").contains(r.getName().toUpperCase(Locale.ROOT))).orElse(false))continue;
            UserAccount user=users.findForUpdate(candidate.getId()).orElseThrow();
            if(user.isDeleted())continue;
            if(user.getBootstrapIdentity()==null&&user.getUsername().matches("staff_(owner|admin|developer)")) {
                user.setBootstrapIdentity(user.getUsername());users.save(user);
            }
            if(user.isGameInitialized())continue;
            // Existing staff who already played must not receive a second starter.
            if(decks.countByUserId(user.getId())==0 && instances.findByUserId(user.getId()).isEmpty()
                && purchases.findByUserIdOrderByPurchasedAtDesc(user.getId()).isEmpty())initializeStarter(user);
            else {user.setGameInitialized(true);users.save(user);}
        }
    }
    /**
     * Checks credentials and account status before recording an eligible login.
     */
    @Transactional
    public UserAccount authenticate(String email,String password) {
        String mail=email==null?"":email.trim().toLowerCase(Locale.ROOT);
        UserAccount user=users.findByEmailForUpdate(mail).orElseThrow(() -> bad());
        if(!user.isActive() || !encoder.matches(password==null?"":password,user.getPasswordHash())) throw bad();

        if(user.isStaffSetupRequired()) return user;
        updateStreak(user);
        return user;
    }
    /**
     * Updates login timestamps and awards daily streak credits at most once per Rome calendar day.
     */
    private void updateStreak(UserAccount user) {
        Instant now=Instant.now();
        LocalDate today=now.atZone(EconomyService.ROMA).toLocalDate();
        LocalDate previous=user.getLastLoginAt()==null?null:user.getLastLoginAt().atZone(EconomyService.ROMA).toLocalDate();
        // Keep the actual last successful access, even within the same day.
        // Daily rewards remain tied to the previous Rome calendar day.
        user.setLastLoginAt(now);
        if(previous==null||!previous.equals(today)) {
            int next=previous!=null&&previous.plusDays(1).equals(today) ? user.getDailyStreak()+1 : 1;
            user.setDailyStreak(next);
            if(next>1) {
                economyService.recordTransaction(user,3,"DAILY_LOGIN",null,null,null);
                return;
            }
        }
        users.save(user);
    }
    /** Records a successful remembered login inside the caller's locked account transaction. */
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void recordRememberedLogin(UserAccount lockedUser){updateStreak(lockedUser);}
    /** First staff setup requires verifying the temporary password. */
    @Transactional
    public UserAccount activateStaff(UserAccount user,String name,String surname,String email,
                                    String oldPassword,String newPassword) {
        boolean staff=roles.findById(user.getRoleId())
            .map(r -> java.util.Set.of("OWNER","ADMIN","DEVELOPER").contains(r.getName().toUpperCase(Locale.ROOT)))
            .orElse(false);
        if(!staff || !user.isStaffSetupRequired())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Configurazione iniziale non necessaria");
        if(!encoder.matches(oldPassword==null?"":oldPassword,user.getPasswordHash()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password iniziale non corretta");
        String n=name==null?"":name.strip(), c=surname==null?"":surname.strip();
        String mail=email==null?"":email.strip().toLowerCase(Locale.ROOT);
        if(n.length()<2||n.length()>80||c.length()<2||c.length()>80||
           !mail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$") || mail.length()>254 || mail.endsWith(".local"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Inserisci nome, cognome ed email reali validi");
        if(users.findByEmailIgnoreCase(mail).filter(other -> !other.getId().equals(user.getId())).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Email gia utilizzata");
        if(!PasswordPolicy.valid(newPassword,12)||
           !newPassword.matches("(?s).*[A-Z].*")||!newPassword.matches("(?s).*[a-z].*")||
           !newPassword.matches("(?s).*[0-9].*")||encoder.matches(newPassword,user.getPasswordHash()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Usa una password nuova di almeno 12 caratteri con maiuscole, minuscole e numeri");
        user.setName(n);user.setSurname(c);user.setEmail(mail);
        user.setPasswordHash(encoder.encode(newPassword));
        user.setStaffSetupRequired(false);
        user.setUpdatedAt(Instant.now());
        updateStreak(user);
        return users.saveAndFlush(user);
    }
    /**
     * Verifies the old password before storing a hash of the replacement password.
     */
    @Transactional
    public UserAccount changePassword(UserAccount user,String oldPassword,String newPassword) {
        String stamp=com.wrinklewars.security.SessionIdentityService.stamp(user);
        user=users.findForUpdate(user.getId()).orElseThrow(AuthService::bad);
        em.refresh(user,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if(!user.isActive()||user.isDeleted()||!stamp.equals(com.wrinklewars.security.SessionIdentityService.stamp(user)))throw bad();
        if(!encoder.matches(oldPassword==null?"":oldPassword,user.getPasswordHash())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password attuale errata");
        if(!PasswordPolicy.valid(newPassword,8)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nuova password non valida");
        user.setPasswordHash(encoder.encode(newPassword));users.saveAndFlush(user);
        rememberedTokens.revokeAll(user.getId());return user;
    }
    private static ResponseStatusException bad() {return new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Email o password non valide");}
}
