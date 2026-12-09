package com.wrinklewars.config;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.RoleRepository;
import com.wrinklewars.repositories.UserAccountRepository;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Fixed demo credentials are defined in
 * STAFF-CREDENTIALS.txt. Personalized staff accounts are never reset.
 * Legacy default staff addresses are supported for upgrades from V7.9.x.
 */
@Configuration
public class StaffConfiguration {
    @org.springframework.beans.factory.annotation.Value("${WW_DEMO_FIXED_STAFF:false}")
    private boolean fixedDemoStaff;

    static record StaffCredential(String role, String username, String email, String password) {}

    /**
     * When running Maven, edit wrinkle-wars-backend/STAFF-CREDENTIALS.txt.
     * The embedded JAR resource is a fallback if the external file
     * does not exist. Never print passwords in logs.
     */
    private static InputStream openCredentials() throws java.io.IOException {
        for (Path path : List.of(Path.of("STAFF-CREDENTIALS.txt"),
                Path.of("wrinkle-wars-backend", "STAFF-CREDENTIALS.txt"))) {
            if (Files.isRegularFile(path)) {
                System.out.println("[STAFF] Staff credentials loaded from: " + path.toAbsolutePath());
                return Files.newInputStream(path);
            }
        }
        InputStream embedded = StaffConfiguration.class.getResourceAsStream("/STAFF-CREDENTIALS.txt");
        if (embedded == null)
            throw new IllegalStateException("STAFF-CREDENTIALS.txt not found");
        System.out.println("[STAFF] Staff credentials loaded from JAR resources");
        return embedded;
    }

    /**
     * Loads and validates bootstrap email and password settings for each staff role.
     * Credentials are read from the configured source and passwords must not be logged.
     */
    static List<StaffCredential> readCredentials() {
        Properties properties = new Properties();
        try (InputStream stream = openCredentials()) {
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read STAFF-CREDENTIALS.txt", e);
        }
        return List.of("OWNER", "ADMIN", "DEVELOPER").stream().map(role -> {
            String email = properties.getProperty(role + "_EMAIL", "").trim().toLowerCase(Locale.ROOT);
            String password = properties.getProperty(role + "_PASSWORD", "");

            // Demo bootstrap credentials accept 8–72 characters; staff must change them at first login.
            if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$") ||
                password.length() < 8 || password.length() > 72)
                throw new IllegalStateException("Invalid bootstrap email or password for " + role);
            return new StaffCredential(role, "staff_" + role.toLowerCase(Locale.ROOT), email, password);
        }).toList();
    }

    private static String legacyDefaultEmail(String role) {
        return role.toLowerCase(Locale.ROOT) + "@staff.wrinklewars.local";
    }

    /**
     * Creates missing staff accounts with first-login setup required, or upgrades legacy
     * bootstrap accounts. Preserves personalized credentials, authorized role changes
     * and suppressed bootstrap roles. Passwords are stored only as encoded hashes.
     */
    @Bean @Order(20)
    public CommandLineRunner initializeStaff(UserAccountRepository users, RoleRepository roles,
                                             PasswordEncoder encoder) {
        return args -> {
            for (StaffCredential c : readCredentials()) {
                var role = roles.findByNameIgnoreCase(c.role())
                    .orElseThrow(() -> new IllegalStateException("Missing role: " + c.role()));
                if(role.isBootstrapSuppressed())continue;
                int roleId=role.getId();
                var existing=users.findAll().stream().filter(u -> c.username().equals(u.getBootstrapIdentity())).findFirst();
                if(existing.isEmpty())existing=users.findByUsernameIgnoreCase(c.username());
                if (existing.isPresent()) {
                    UserAccount staff = existing.get();
                    if(staff.isDeleted())continue;
                    if (c.username().equals(staff.getBootstrapIdentity()) && !java.util.Objects.equals(staff.getRoleId(), roleId)) {
                        System.out.println("[STAFF] Role changed by authorized staff: preserved"); continue;
                    }
                    if (!java.util.Objects.equals(staff.getRoleId(), roleId))
                        throw new IllegalStateException("Username staff " + c.username()
                            + " already assigned to a different role");

                    String savedEmail = staff.getEmail();
                    boolean matchesLegacyDefault = legacyDefaultEmail(c.role()).equalsIgnoreCase(savedEmail);
                    boolean matchesCurrentDefault = c.email().equalsIgnoreCase(savedEmail);

                    // Explicit demo mode restores only recognized bootstrap identities.
                    // Never re-enable a disabled account or override a role change/suppression.
                    if (fixedDemoStaff && (c.username().equals(staff.getBootstrapIdentity()) ||
                        (staff.getBootstrapIdentity() == null && c.username().equals(staff.getUsername()) &&
                         (matchesLegacyDefault || matchesCurrentDefault)))) {
                        if (users.findByEmailIgnoreCase(c.email()).filter(other -> !other.getId().equals(staff.getId())).isPresent())
                            throw new IllegalStateException("Demo staff email already assigned to another account");
                        boolean changed = false;
                        if (!matchesCurrentDefault) { staff.setEmail(c.email()); changed = true; }
                        if (!encoder.matches(c.password(), staff.getPasswordHash())) {
                            staff.setPasswordHash(encoder.encode(c.password())); changed = true;
                        }
                        if (staff.isStaffSetupRequired()) { staff.setStaffSetupRequired(false); changed = true; }
                        if (staff.getBootstrapIdentity() == null) { staff.setBootstrapIdentity(c.username()); changed = true; }
                        if (changed) {
                            staff.clearPasswordReset();
                            staff.setUpdatedAt(Instant.now());
                            users.saveAndFlush(staff);
                        }
                        System.out.println("[STAFF] " + c.role() + " demo credentials configured");
                        continue;
                    }

                    // A personalized email identifies an already activated staff account.
                    // The bootstrap email with a cleared setup flag is also preserved.
                    if ((!matchesLegacyDefault && !matchesCurrentDefault) ||
                        (matchesCurrentDefault && !staff.isStaffSetupRequired())) {
                        System.out.println("[STAFF] " + c.role()
                            + " already configured: personal credentials preserved");
                        continue;
                    }

                    boolean changed = false;
                    if (matchesLegacyDefault) {
                        if (users.existsByEmailIgnoreCase(c.email()))
                            throw new IllegalStateException("Bootstrap email " + c.email()
                                + " already in use: cannot migrate " + c.role());
                        staff.setEmail(c.email());
                        changed = true;
                    }
                    if (!encoder.matches(c.password(), staff.getPasswordHash())) {
                        staff.setPasswordHash(encoder.encode(c.password()));
                        changed = true;
                    }
                    if (!staff.isStaffSetupRequired()) {
                        staff.setStaffSetupRequired(true);
                        changed = true;
                    }
                    if (changed) {
                        staff.setUpdatedAt(Instant.now());
                        users.saveAndFlush(staff);
                    }
                    System.out.println("[STAFF] " + c.role() + " ready for first login: " + c.email());
                    continue;
                }

                if (users.existsByEmailIgnoreCase(c.email()))
                    throw new IllegalStateException("Conflitto con l'account staff " + c.role()
                        + ": email iniziale gia' usata da un altro utente");
                UserAccount staff = new UserAccount(c.username(), c.email(),
                    encoder.encode(c.password()), roleId);
                staff.setStaffSetupRequired(!fixedDemoStaff);
                staff.setBootstrapIdentity(c.username());
                users.saveAndFlush(staff);
                System.out.println("[STAFF] " + c.role() + " created: " + c.email());
            }
        };
    }
}
