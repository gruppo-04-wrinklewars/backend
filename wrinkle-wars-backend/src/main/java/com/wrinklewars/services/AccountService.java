package com.wrinklewars.services;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Coordinates account profile changes, deactivation and physical erasure with related resource cleanup.
 */
@Service
public class AccountService {
    @org.springframework.beans.factory.annotation.Value("${WW_DEMO_FIXED_STAFF:false}")
    private boolean fixedDemoStaff;

    private final EntityManager em;
    private final UserAccountRepository users;
    private final SocialService social;
    private final RememberMeTokenRepository rememberedTokens;
    public AccountService(EntityManager em,UserAccountRepository users,SocialService social,RememberMeTokenRepository rememberedTokens) {
        this.em=em;this.users=users;this.social=social;this.rememberedTokens=rememberedTokens;
    }
    @Transactional
    public UserAccount profile(UserAccount user,String name,String surname,String nickname,String mail) {
        if (com.wrinklewars.security.DemoStaffPolicy.fixed(fixedDemoStaff, user) && mail != null && !mail.trim().equalsIgnoreCase(user.getEmail()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Credenziali staff dimostrative fisse");
        if(nickname!=null) {
            String n=nickname.trim();
            if(n.length()<2||n.length()>50)throw bad("Nickname non valido");
            if(users.findByUsernameIgnoreCase(n).filter(x->!x.getId().equals(user.getId())).isPresent())throw bad("Nickname già utilizzato");
            user.setUsername(n);
        }
        if(mail!=null) {
            String email=mail.trim().toLowerCase(Locale.ROOT);
            if(email.length()>254||!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))throw bad("Email non valida");
            if(users.findByEmailIgnoreCase(email).filter(x->!x.getId().equals(user.getId())).isPresent())throw bad("Email già utilizzata");
            user.setEmail(email);
        }
        if(name!=null){if(name.length()>80)throw bad("Nome troppo lungo");user.setName(name.trim());}
        if(surname!=null){if(surname.length()>80)throw bad("Cognome troppo lungo");user.setSurname(surname.trim());}
        user.setUpdatedAt(Instant.now());return users.save(user);
    }
    /**
     * Deactivates the authenticated account under the account lifecycle rules.
     */
    @Transactional
    public void deactivate(UserAccount user) {
        user=users.findForUpdate(user.getId()).orElseThrow();
        if(user.isDeleted())throw bad("Account eliminato");
        social.expire();
        // Closed requests no longer reserve physical cards.
        user.setActive(false);user.setDeactivatedAt(Instant.now());users.saveAndFlush(user);
        rememberedTokens.revokeAll(user.getId());
    }
    /** Hard deletion. Shared game results no longer refer to an account row. */
    @Transactional
    public void delete(UserAccount original) {
        UserAccount user=users.findForUpdate(original.getId()).orElseThrow();
        int id=user.getId();
        String email=user.getEmail().toLowerCase(Locale.ROOT);
        String nickname=user.getUsername();
        social.cancelPendingForAccount(id);
        em.flush();
        // Preserve only a role-level provisioning setting, not the erased staff identity.
        String bootstrap=user.getBootstrapIdentity();
        if(bootstrap==null && nickname.matches("staff_(owner|admin|developer)")) {
            Role role=em.find(Role.class,user.getRoleId());
            if(role!=null && nickname.equals("staff_"+role.getName().toLowerCase(Locale.ROOT)))bootstrap=nickname;
        }
        if(bootstrap!=null && bootstrap.matches("staff_(owner|admin|developer)")) {
            em.createNativeQuery("UPDATE roles SET bootstrap_suppressed=true WHERE upper(name)=:role")
                .setParameter("role",bootstrap.substring(6).toUpperCase(Locale.ROOT)).executeUpdate();
        }
        // Remove audit records containing this account, its personal fields or owned records.
        exec("DELETE FROM backoffice_audit_logs WHERE operator_id=:uid OR (table_name='users' AND record_id=CAST(:uid AS text))",id);
        em.createNativeQuery("""
            DELETE FROM backoffice_audit_logs WHERE details IS NOT NULL AND
            (strpos(lower(details),lower(CAST(to_json(CAST(:mail AS text)) AS text)))>0 OR
             strpos(details,CAST(to_json(CAST(:nickname AS text)) AS text))>0 OR
             details ~ :userReference)
            """).setParameter("mail",email).setParameter("nickname",nickname)
            .setParameter("userReference","\"(userId|operatorId|authorId|senderId|recipientId|challengerId|opponentId|winnerId|previousOwnerId|newOwnerId)\"[[:space:]]*:[[:space:]]*"+id+"([,}[:space:]]|$)")
            .executeUpdate();
        em.createNativeQuery("DELETE FROM backoffice_audit_logs WHERE table_name='support_messages' AND record_id IN (SELECT CAST(id AS text) FROM support_messages WHERE user_id=:uid OR lower(email)=:mail)")
            .setParameter("uid",id).setParameter("mail",email).executeUpdate();
        exec("DELETE FROM backoffice_audit_logs WHERE table_name='ticket_replies' AND record_id IN (SELECT CAST(id AS text) FROM ticket_replies WHERE author_id=:uid OR ticket_id IN (SELECT id FROM support_messages WHERE user_id=:uid))",id);
        // Audit rows may refer indirectly to owned resources via the record ID.
        for(String table:java.util.List.of("decks","card_instances","pack_purchases","credit_transactions","cookie_preferences","privacy_acceptances","consent_history"))
            exec("DELETE FROM backoffice_audit_logs WHERE table_name='"+table+"' AND record_id IN (SELECT CAST(id AS text) FROM "+table+" WHERE user_id=:uid)",id);
        exec("DELETE FROM backoffice_audit_logs WHERE table_name='deck_compositions' AND record_id IN (SELECT CAST(id AS text) FROM deck_compositions WHERE deck_id IN (SELECT id FROM decks WHERE user_id=:uid))",id);
        exec("DELETE FROM backoffice_audit_logs WHERE table_name='pack_purchase_cards' AND record_id IN (SELECT CAST(id AS text) FROM pack_purchase_cards WHERE purchase_id IN (SELECT id FROM pack_purchases WHERE user_id=:uid) OR card_instance_id IN (SELECT id FROM card_instances WHERE user_id=:uid))",id);
        // Preserve other recipients' notices without retaining the erased actor identity.
        exec("DELETE FROM notifications WHERE user_id=:uid",id);
        exec("UPDATE notifications SET actor_id=NULL WHERE actor_id=:uid",id);
        exec("DELETE FROM cookie_preferences WHERE user_id=:uid",id);
        exec("DELETE FROM privacy_acceptances WHERE user_id=:uid",id);
        exec("DELETE FROM consent_history WHERE user_id=:uid",id);
        exec("DELETE FROM ticket_replies WHERE author_id=:uid OR ticket_id IN (SELECT id FROM support_messages WHERE user_id=:uid)",id);
        em.createNativeQuery("DELETE FROM ticket_replies WHERE ticket_id IN (SELECT id FROM support_messages WHERE lower(email)=:mail)")
            .setParameter("mail",email).executeUpdate();
        em.createNativeQuery("DELETE FROM support_messages WHERE user_id=:uid OR lower(email)=:mail")
            .setParameter("uid",id).setParameter("mail",email).executeUpdate();
        // Match logs already contain the complete battle simulation. A random grouping key
        // per survivor and completion day prevents deletion from restoring consumed slots.
        // The random secret is discarded; it cannot identify or recreate the deleted user.
        em.createNativeQuery("""
            UPDATE challenges c SET
                erased_opponent_slot_key=CASE WHEN c.status='COMPLETED' OR EXISTS(SELECT 1 FROM active_battles b WHERE b.challenge_id=c.id)
                    THEN md5(concat(:secret,':',CASE WHEN c.challenger_id=:uid THEN c.opponent_id ELSE c.challenger_id END,':',
                    CAST((COALESCE(c.completed_at,(SELECT b.expected_end_at FROM active_battles b WHERE b.challenge_id=c.id)) AT TIME ZONE 'Europe/Rome') AS date)))
                    ELSE NULL END,
                deleted_winner=COALESCE(c.deleted_winner,false) OR COALESCE(c.winner_id=:uid,false)
                    OR EXISTS(SELECT 1 FROM active_battles b WHERE b.challenge_id=c.id AND b.winner_id=:uid),
                winner_id=CASE WHEN c.winner_id=:uid THEN NULL ELSE c.winner_id END,
                challenger_deck_id=CASE WHEN c.challenger_id=:uid THEN NULL ELSE c.challenger_deck_id END,
                opponent_deck_id=CASE WHEN c.opponent_id=:uid THEN NULL ELSE c.opponent_deck_id END,
                challenger_id=CASE WHEN c.challenger_id=:uid THEN NULL ELSE c.challenger_id END,
                opponent_id=CASE WHEN c.opponent_id=:uid THEN NULL ELSE c.opponent_id END,
                version=version+1
            WHERE c.challenger_id=:uid OR c.opponent_id=:uid
            """).setParameter("uid",id).setParameter("secret",java.util.UUID.randomUUID().toString()).executeUpdate();
        exec("UPDATE active_battles SET winner_id=NULL WHERE winner_id=:uid",id);
        // Preserve the survivor's snapshots and detach references to copies now being deleted.
        exec("DELETE FROM challenge_card_snapshots WHERE user_id=:uid",id);
        exec("UPDATE challenge_card_snapshots SET card_instance_id=NULL WHERE card_instance_id IN (SELECT id FROM card_instances WHERE user_id=:uid)",id);
        exec("UPDATE challenges SET challenger_deck_id=NULL, version=version+1 WHERE challenger_deck_id IN (SELECT id FROM decks WHERE user_id=:uid)",id);
        exec("UPDATE challenges SET opponent_deck_id=NULL, version=version+1 WHERE opponent_deck_id IN (SELECT id FROM decks WHERE user_id=:uid)",id);
        exec("DELETE FROM deck_compositions WHERE deck_id IN (SELECT id FROM decks WHERE user_id=:uid)",id);
        exec("DELETE FROM decks WHERE user_id=:uid",id);
        exec("DELETE FROM credit_transactions WHERE user_id=:uid",id);
        exec("UPDATE credit_transactions SET opponent_id=NULL WHERE opponent_id=:uid",id);
        exec("UPDATE credit_transactions SET purchase_id=NULL WHERE purchase_id IN (SELECT id FROM pack_purchases WHERE user_id=:uid)",id);
        exec("DELETE FROM pack_purchase_cards WHERE purchase_id IN (SELECT id FROM pack_purchases WHERE user_id=:uid) OR card_instance_id IN (SELECT id FROM card_instances WHERE user_id=:uid)",id);
        exec("DELETE FROM pack_purchases WHERE user_id=:uid",id);
        // Pending trades have already been cancelled and both reservations released.
        // Preserve only the other participant's shared history, never the erased owner's cards.
        exec("UPDATE trades SET sender_id=NULL, version=version+1 WHERE sender_id=:uid",id);
        exec("UPDATE trades SET recipient_id=NULL, version=version+1 WHERE recipient_id=:uid",id);
        exec("DELETE FROM offered_trade_cards WHERE card_instance_id IN (SELECT id FROM card_instances WHERE user_id=:uid)",id);
        exec("DELETE FROM accepted_trade_cards WHERE card_instance_id IN (SELECT id FROM card_instances WHERE user_id=:uid)",id);
        exec("DELETE FROM card_transfer_history WHERE card_instance_id IN (SELECT id FROM card_instances WHERE user_id=:uid)",id);
        exec("UPDATE card_transfer_history SET previous_owner_id=NULL WHERE previous_owner_id=:uid",id);
        exec("UPDATE card_transfer_history SET new_owner_id=NULL WHERE new_owner_id=:uid",id);
        exec("DELETE FROM card_instances WHERE user_id=:uid",id);
        // Drop records that no surviving participant can see, including both-erased matches.
        em.createNativeQuery("UPDATE credit_transactions SET challenge_id=NULL WHERE challenge_id IN (SELECT id FROM challenges WHERE challenger_id IS NULL AND opponent_id IS NULL)").executeUpdate();
        em.createNativeQuery("DELETE FROM active_battles WHERE challenge_id IN (SELECT id FROM challenges WHERE challenger_id IS NULL AND opponent_id IS NULL)").executeUpdate();
        em.createNativeQuery("DELETE FROM challenge_card_snapshots WHERE challenge_id IN (SELECT id FROM challenges WHERE challenger_id IS NULL AND opponent_id IS NULL)").executeUpdate();
        em.createNativeQuery("DELETE FROM challenges WHERE challenger_id IS NULL AND opponent_id IS NULL").executeUpdate();
        em.createNativeQuery("UPDATE credit_transactions SET trade_id=NULL WHERE trade_id IN (SELECT id FROM trades WHERE sender_id IS NULL AND recipient_id IS NULL)").executeUpdate();
        for(String table:java.util.List.of("offered_trade_cards","accepted_trade_cards","requested_trade_cards","card_transfer_history"))
            em.createNativeQuery("DELETE FROM "+table+" WHERE trade_id IN (SELECT id FROM trades WHERE sender_id IS NULL AND recipient_id IS NULL)").executeUpdate();
        em.createNativeQuery("DELETE FROM trades WHERE sender_id IS NULL AND recipient_id IS NULL").executeUpdate();
        // The account itself (including avatar, password hash, nickname, roles and balance) is removed.
        exec("DELETE FROM users WHERE id=:uid",id);
        em.clear();
    }
    /** Hibernate update does not relax old NOT NULL constraints reliably. Do it explicitly. */
    @Transactional
    public void migrateErasureSchema() {
        for(String ddl:java.util.List.of(
            "ALTER TABLE challenges ALTER COLUMN challenger_id DROP NOT NULL",
            "ALTER TABLE challenges ALTER COLUMN opponent_id DROP NOT NULL",
            "ALTER TABLE trades ALTER COLUMN sender_id DROP NOT NULL",
            "ALTER TABLE trades ALTER COLUMN recipient_id DROP NOT NULL",
            "ALTER TABLE card_transfer_history ALTER COLUMN previous_owner_id DROP NOT NULL",
            "ALTER TABLE card_transfer_history ALTER COLUMN new_owner_id DROP NOT NULL",
            "ALTER TABLE challenge_card_snapshots ALTER COLUMN card_instance_id DROP NOT NULL"))
            em.createNativeQuery(ddl).executeUpdate();
    }
    private int exec(String sql,Integer id){return em.createNativeQuery(sql).setParameter("uid",id).executeUpdate();}
    private static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
