package com.wrinklewars.security;

import com.wrinklewars.entities.UserAccount;
import java.util.Set;

/** Fixed credentials are an explicit demo-only policy for provisioned staff identities. */
public final class DemoStaffPolicy {
    private static final Set<String> IDENTITIES = Set.of("staff_owner", "staff_admin", "staff_developer");
    private DemoStaffPolicy() {}
    public static boolean fixed(boolean enabled, UserAccount user) {
        return enabled && user != null && user.getBootstrapIdentity() != null && IDENTITIES.contains(user.getBootstrapIdentity());
    }
}
