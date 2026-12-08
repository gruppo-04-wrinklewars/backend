package com.wrinklewars;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.repositories.RememberMeTokenRepository;
import com.wrinklewars.security.DemoStaffPolicy;
import com.wrinklewars.services.PasswordResetService;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.anyString;

class DemoStaffPolicyTest {
    @Test void onlyRecognizedBootstrapIdentitiesAreFixedWhenEnabled() {
        UserAccount u = new UserAccount("staff_admin", "demo@example.invalid", "hash", 2);
        assertFalse(DemoStaffPolicy.fixed(true, u));
        for (String id : new String[]{"staff_owner", "staff_admin", "staff_developer"}) {
            u.setBootstrapIdentity(id);
            assertTrue(DemoStaffPolicy.fixed(true, u));
            assertFalse(DemoStaffPolicy.fixed(false, u));
        }
        u.setBootstrapIdentity("unknown");
        assertFalse(DemoStaffPolicy.fixed(true, u));
    }
    @Test void fixedStaffCannotReceiveOrConsumeResetToken() {
        var users = mock(UserAccountRepository.class);
        var encoder = mock(PasswordEncoder.class);
        var remembered = mock(RememberMeTokenRepository.class);
        var service = new PasswordResetService(users, encoder, remembered);
        ReflectionTestUtils.setField(service, "fixedDemoStaff", true);
        var u = new UserAccount("staff_admin", "demo@example.invalid", "hash", 2);
        u.setId(1); u.setActive(true); u.setStaffSetupRequired(false); u.setBootstrapIdentity("staff_admin");
        u.issuePasswordReset("old-hash", Instant.now().plusSeconds(600));
        when(users.findByEmailForUpdate(u.getEmail())).thenReturn(Optional.of(u));
        when(users.findByResetTokenForUpdate(anyString())).thenReturn(Optional.of(u));
        assertTrue(service.issue(u.getEmail()).isEmpty());
        assertThrows(ResponseStatusException.class, () -> service.reset("A".repeat(43), "NewPassword123!"));
        assertEquals("hash", u.getPasswordHash());
        verify(users, never()).saveAndFlush(u);
        verifyNoInteractions(encoder, remembered);
    }
}
