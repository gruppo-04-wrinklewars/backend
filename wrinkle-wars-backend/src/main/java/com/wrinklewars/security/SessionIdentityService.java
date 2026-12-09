package com.wrinklewars.security;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Always re-fetch the account; never store managed entities in the HTTP session. */
@Component
public class SessionIdentityService {
    public static final String KEY = "wrinklewars.user";
    private final UserAccountRepository repository;
    private final RememberMeHttp remembered;
    private final com.wrinklewars.services.AuthService auth;
    private static final Duration ONLINE_WINDOW = Duration.ofMinutes(2);
    private record Seen(Integer userId, HttpSession session, Instant at) {}
    private final Map<String, Seen> presence = new ConcurrentHashMap<>();

    /** Presence is a short-lived, authenticated activity signal, not a persisted login. */
    public void recordPresence(HttpServletRequest request, UserAccount user) {
        if (user.isStaffSetupRequired() || !user.isActive() || user.isDeleted()) return;
        HttpSession session = request.getSession(false);
        if (session == null) return;
        try {
            String id = session.getId();
            if (id != null && user.getId().equals(session.getAttribute(KEY)) &&
                    stamp(user).equals(session.getAttribute(STAMP))) {
                presence.put(id, new Seen(user.getId(), session, Instant.now()));
            }
        } catch (IllegalStateException ignored) { /* Session was invalidated concurrently. */ }
    }

    /**
     * Checks the online time window and confirms that the session still belongs to the same account.
     */
    private boolean recentSession(String id, Seen seen, Instant now) {
        if (!now.isBefore(seen.at().plus(ONLINE_WINDOW))) return false;
        try {
            return id.equals(seen.session().getId()) &&
                seen.userId().equals(seen.session().getAttribute(KEY));
        } catch (IllegalStateException ex) { return false; }
    }

    /** Check current account stamps too: password/role changes revoke old presence. */
    public Set<Integer> onlinePlayerIds(Collection<UserAccount> candidates) {
        Map<Integer, UserAccount> accounts = new HashMap<>();
        for (UserAccount user : candidates) accounts.put(user.getId(), user);
        Set<Integer> online = new HashSet<>();
        Instant now = Instant.now();
        presence.forEach((id, seen) -> {
            if (!recentSession(id, seen, now)) { presence.remove(id, seen); return; }
            UserAccount user = accounts.get(seen.userId());
            if (user == null || !user.isActive() || user.isDeleted() || user.isStaffSetupRequired()) return;
            try {
                if (stamp(user).equals(seen.session().getAttribute(STAMP)) &&
                    (remembered==null || remembered.active(user,seen.session().getAttribute(RememberMeHttp.DEVICE)))) online.add(user.getId());
            } catch (IllegalStateException ex) { presence.remove(id, seen); }
        });
        return online;
    }

    /**
     * Counts accounts with recent, valid authenticated activity.
     */
    public int onlineCount() {
        Set<Integer> ids = new HashSet<>();
        Instant now = Instant.now();
        presence.forEach((id, seen) -> { if (recentSession(id, seen, now)) ids.add(seen.userId()); });
        return onlinePlayerIds(repository.findAllById(ids)).size();
    }

    /**
     * Discards stale presence records without changing persistent account data.
     */
    @Scheduled(fixedDelay = 60000)
    public void prunePresence() {
        Instant now = Instant.now();
        presence.forEach((id, seen) -> { if (!recentSession(id, seen, now)) presence.remove(id, seen); });
    }
    public static final String STAMP = KEY + ".stamp";
    /**
     * Derives a fingerprint from password, role and private revocation epoch; reversible account changes cannot revive old sessions.
     */
    public static String stamp(UserAccount user) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((user.getPasswordHash()+":"+user.getRoleId()+(user.authEpoch()==null?"":":"+user.authEpoch())).getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    /**
     * Rotates the session identifier and binds the current account identity and credential stamp.
     */
    public static void bind(HttpServletRequest req, UserAccount user) {
        HttpSession session=req.getSession(true); req.changeSessionId();
        session.setMaxInactiveInterval(30*60);
        session.removeAttribute(RememberMeHttp.DEVICE);
        session.setAttribute(KEY,user.getId()); session.setAttribute(STAMP,stamp(user));
    }
    /** Constructor retained for isolated presence and identity tests. */
    public SessionIdentityService(UserAccountRepository repository) { this(repository,null,null); }
    public SessionIdentityService(UserAccountRepository repository,RememberMeHttp remembered) {this(repository,remembered,null);}
    @org.springframework.beans.factory.annotation.Autowired
    public SessionIdentityService(UserAccountRepository repository,RememberMeHttp remembered,com.wrinklewars.services.AuthService auth) {
        this.repository=repository;this.remembered=remembered;this.auth=auth;
    }
    /**
     * Reloads the authenticated account and rejects invalid or revoked sessions.
     * Staff accounts awaiting first-login setup may access only the identity and activation endpoints.
     */
    public UserAccount require(HttpServletRequest request) {
        UserAccount user=resolve(request);
        if(user==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Accesso richiesto");
        return user;
    }
    /** Resolve support submission identity after CSRF; only absent or invalid passive credentials are anonymous.
     * A stale authenticated session still fails and is never replaced by another remembered identity.
     */
    public UserAccount forSupportSubmission(HttpServletRequest request) {
        return resolve(request);
    }
    private UserAccount resolve(HttpServletRequest request) {
        HttpSession session=request.getSession(false);
        Object value=session==null?null:session.getAttribute(KEY);
        UserAccount user;
        if(value instanceof Integer id) {
            // Never replace a revoked authenticated identity with another cookie identity in the same request.
            user=repository.findById(id).orElseThrow(() -> {
                request.getSession(false).invalidate();
                return new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Account non disponibile");
            });
        }else {
            user=remembered==null?null:remembered.restore(request);
            if(user==null)return null;
        }
        if (!user.isActive() || user.isDeleted()) { request.getSession(false).invalidate(); throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Account disattivato"); }
        if (!stamp(user).equals(request.getSession(false).getAttribute(STAMP)) ||
            (remembered!=null && !remembered.active(user,request.getSession(false).getAttribute(RememberMeHttp.DEVICE)))) {
            request.getSession(false).invalidate();
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Sessione scaduta: accedi nuovamente");
        }
        if (user.isStaffSetupRequired()) {
            String uri=request.getRequestURI();
            if (!uri.equals("/api/auth/me") && !uri.equals("/api/auth/staff/activate"))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "STAFF_SETUP_REQUIRED: completa nome, cognome, email e cambio password dal modulo di primo accesso");
        }
        if(auth!=null&&!user.isStaffSetupRequired()) {
            HttpSession current=request.getSession(false);
            user=auth.recordAuthenticatedAccess(user,(String)current.getAttribute(STAMP),current.getAttribute(RememberMeHttp.DEVICE));
            if(user==null){current.invalidate();throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Sessione scaduta: accedi nuovamente");}
        }
        recordPresence(request, user);
        return user;
    }
}
