package com.wrinklewars.services;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Issues and consumes password recovery tokens under the account row lock. */
@Service
public class PasswordResetService {
    @org.springframework.beans.factory.annotation.Value("${WW_DEMO_FIXED_STAFF:false}")
    private boolean fixedDemoStaff;

    static final long TOKEN_TTL_MINUTES = 15;
    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final com.wrinklewars.repositories.RememberMeTokenRepository rememberedTokens;
    private final SecureRandom random = new SecureRandom();
    public PasswordResetService(UserAccountRepository users, PasswordEncoder encoder,
        com.wrinklewars.repositories.RememberMeTokenRepository rememberedTokens) {
        this.users = users; this.encoder = encoder; this.rememberedTokens=rememberedTokens;
    }
    /** Transient delivery payload: never serialize it to a client or log it. */
    public record Delivery(String email, String token, String nickname) {
        @Override public String toString() { return "Password reset delivery [redacted]"; }
    }
    @Transactional
    public Optional<Delivery> issue(String email) {
        if (email == null || email.length() > 254) return Optional.empty();
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        UserAccount user = users.findByEmailForUpdate(normalized).orElse(null);
        Instant now = Instant.now();
        if (!eligible(user) || user.resetRequestedRecently(now)) return Optional.empty();
        byte[] bytes = new byte[32]; random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        user.issuePasswordReset(hash(token), now.plusSeconds(TOKEN_TTL_MINUTES * 60));
        users.saveAndFlush(user);
        return Optional.of(new Delivery(user.getEmail(), token, user.getUsername()));
    }
    @Transactional
    public void reset(String token, String password) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) throw invalid();
        if (!PasswordPolicy.valid(password,8))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nuova password non valida");
        String hash = hash(token);
        UserAccount user = users.findByResetTokenForUpdate(hash).orElse(null);
        if (!eligible(user) || !user.matchesPasswordReset(hash, Instant.now())) throw invalid();
        user.setPasswordHash(encoder.encode(password));
        user.clearPasswordReset();
        user.setUpdatedAt(Instant.now());
        users.saveAndFlush(user);
        rememberedTokens.revokeAll(user.getId());
        // Existing session stamps include the password hash and revocation epoch.
    }
    private boolean eligible(UserAccount user) {
        return user != null && user.isActive() && !user.isDeleted() && !user.isStaffSetupRequired() && !com.wrinklewars.security.DemoStaffPolicy.fixed(fixedDemoStaff, user);
    }
    static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 unavailable", ex); }
    }
    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Link di recupero non valido o scaduto");
    }
}
