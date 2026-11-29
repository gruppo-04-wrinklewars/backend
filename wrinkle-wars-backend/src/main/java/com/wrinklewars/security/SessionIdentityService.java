package com.wrinklewars.security;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Always re-fetch the account; never store managed entities in the HTTP session. */
@Component
public class SessionIdentityService {
    public static final String KEY = "wrinklewars.user";
    private final UserAccountRepository repository;
    public static final String STAMP = KEY + ".stamp";
    public static String stamp(UserAccount user) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((user.getPasswordHash()+":"+user.getRoleId()).getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    public static void bind(HttpServletRequest req, UserAccount user) {
        HttpSession session=req.getSession(true); req.changeSessionId();
        session.setAttribute(KEY,user.getId()); session.setAttribute(STAMP,stamp(user));
    }
    public SessionIdentityService(UserAccountRepository repository) { this.repository = repository; }
    public UserAccount require(HttpServletRequest request) {
        Object value = request.getSession(false) == null ? null : request.getSession(false).getAttribute(KEY);
        if (!(value instanceof Integer id)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Accesso richiesto");
        UserAccount user = repository.findById(id).orElseThrow(() -> {
            request.getSession(false).invalidate();
            return new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Account non disponibile");
        });
        if (!user.isActive() || user.isDeleted()) { request.getSession(false).invalidate(); throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Account disattivato"); }
        if (!stamp(user).equals(request.getSession(false).getAttribute(STAMP))) {
            request.getSession(false).invalidate();
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Sessione scaduta: accedi nuovamente");
        }
        if (user.isStaffSetupRequired()) {
            String uri=request.getRequestURI();
            if (!uri.equals("/api/auth/me") && !uri.equals("/api/auth/staff/activate"))
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "STAFF_SETUP_REQUIRED: completa nome, cognome, email e cambio password dal modulo di primo accesso");
        }
        return user;
    }
}
