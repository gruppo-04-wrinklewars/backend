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
    @org.springframework.beans.factory.annotation.Value("${WW_DEMO_FIXED_STAFF:false}")
    private boolean fixedDemoStaff;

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
    private final DailyAccessService dailyAccess;
    public AuthService(UserAccountRepository users,RoleRepository roles,
        CardPackRepository packs,PackPurchaseRepository purchases,
        ElderCardRepository elders,CardInstanceRepository instances,
        DeckRepository decks,DeckCompositionRepository compositions,
        GameModeConfigurationRepository gameModes,
        PasswordEncoder encoder,EconomyService economyService,RememberMeTokenRepository rememberedTokens,DailyAccessService dailyAccess) {
        this.users=users;this.roles=roles;this.packs=packs;
        this.purchases=purchases;this.elders=elders;this.instances=instances;
        this.decks=decks;this.compositions=compositions;this.gameModes=gameModes;
        this.encoder=encoder;this.economyService=economyService;this.rememberedTokens=rememberedTokens;this.dailyAccess=dailyAccess;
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
        Instant now=Instant.now();
        user.setDailyStreak(1);user.setLastLoginAt(now);
        user = users.saveAndFlush(user);
        dailyAccess.recordLocked(user.getId(),now.atZone(EconomyService.ROMA).toLocalDate());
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
    private void updateStreak(UserAccount user) {updateStreak(user,Instant.now(),true);}

    private static LocalDate accessDate(UserAccount user){
        return user.getLastLoginAt()==null?null:user.getLastLoginAt().atZone(EconomyService.ROMA).toLocalDate();
    }

    private void updateStreak(UserAccount user,Instant now,boolean explicitLogin) {
        LocalDate today=now.atZone(EconomyService.ROMA).toLocalDate();
        LocalDate previous=accessDate(user);
        // Never move the reward cursor backwards after a clock correction.
        if(previous!=null&&previous.isAfter(today))return;
        dailyAccess.recordLocked(user.getId(),today);
        if(today.equals(previous)) {
            if(explicitLogin&&now.isAfter(user.getLastLoginAt())) {
                user.setLastLoginAt(now);users.save(user);
            }
            return;
        }
        user.setLastLoginAt(now);
        int next=previous!=null&&previous.plusDays(1).equals(today)?user.getDailyStreak()+1:1;
        user.setDailyStreak(next);
        if(next>1)economyService.recordDailyLogin(user,now);
        else users.save(user);
    }

    /**
     * First valid activity of a new Rome day counts as an access. Reload under the same
     * account lock as password/remembered login before changing attendance or economy.
     * A same-day observed account needs no write; a legacy same-day account may gain its
     * first calendar observation without gaining a second reward.
     * Returns null if the credential was revoked while acquiring the lock.
     */
    @Transactional
    public UserAccount recordAuthenticatedAccess(UserAccount observed,String expectedStamp,Object device) {
        LocalDate today=LocalDate.now(EconomyService.ROMA);
        if(today.equals(accessDate(observed))&&dailyAccess.recorded(observed.getId(),today))return observed;
        UserAccount locked=users.findForUpdate(observed.getId()).orElse(null);
        if(locked==null)return null;
        em.refresh(locked,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if(!locked.isActive()||locked.isDeleted()||locked.isStaffSetupRequired()||
            !com.wrinklewars.security.SessionIdentityService.stamp(locked).equals(expectedStamp))return null;
        if(device!=null&&(!(device instanceof java.util.UUID id)||
            !rememberedTokens.existsByIdAndUserIdAndCredentialStampAndExpiresAtAfter(id,locked.getId(),expectedStamp,Instant.now())))return null;
        updateStreak(locked,Instant.now(),false);
        return locked;
    }
    /** Records a successful remembered login inside the caller's locked account transaction. */
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void recordRememberedLogin(UserAccount lockedUser){updateStreak(lockedUser);}
    /** First staff setup requires verifying the temporary password. */
    @Transactional
    public UserAccount activateStaff(UserAccount user,String name,String surname,String email,
                                    String oldPassword,String newPassword) {
        String expectedStamp=com.wrinklewars.security.SessionIdentityService.stamp(user);
        user=users.findForUpdate(user.getId()).orElseThrow(AuthService::bad);
        if(em!=null)em.refresh(user,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if(!user.isActive()||user.isDeleted()||!expectedStamp.equals(com.wrinklewars.security.SessionIdentityService.stamp(user)))throw bad();
        if (com.wrinklewars.security.DemoStaffPolicy.fixed(fixedDemoStaff, user)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Credenziali staff dimostrative fisse");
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
        Integer accountId=user.getId();
        if(users.findByEmailIgnoreCase(mail).filter(other -> !other.getId().equals(accountId)).isPresent())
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
        if (com.wrinklewars.security.DemoStaffPolicy.fixed(fixedDemoStaff, user)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Credenziali staff dimostrative fisse");
        if(!encoder.matches(oldPassword==null?"":oldPassword,user.getPasswordHash())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password attuale errata");
        if(!PasswordPolicy.valid(newPassword,8)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nuova password non valida");
        user.setPasswordHash(encoder.encode(newPassword));users.saveAndFlush(user);
        rememberedTokens.revokeAll(user.getId());return user;
    }
    private static ResponseStatusException bad() {return new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Email o password non valide");}
}
