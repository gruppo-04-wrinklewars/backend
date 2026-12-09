package com.wrinklewars;
import com.wrinklewars.security.*;

import com.wrinklewars.entities.Role;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Checks initial staff activation, role restrictions and revocation of sessions after password changes using synthetic fixtures. */
class StaffOnboardingTest {
    UserAccountRepository users=mock(UserAccountRepository.class);
    RoleRepository roles=mock(RoleRepository.class);
    PasswordEncoder encoder=mock(PasswordEncoder.class);
    AuthService service(){
        return new AuthService(users,roles,mock(CardPackRepository.class),
            mock(PackPurchaseRepository.class),mock(ElderCardRepository.class),
            mock(CardInstanceRepository.class),mock(DeckRepository.class),
            mock(DeckCompositionRepository.class),mock(GameModeConfigurationRepository.class),
            encoder,mock(EconomyService.class),mock(com.wrinklewars.repositories.RememberMeTokenRepository.class),mock(DailyAccessService.class));
    }
    UserAccount pending(){
        UserAccount user=new UserAccount("staff_admin","admin@staff.wrinklewars.local","hash",2);
        user.setId(14);user.setStaffSetupRequired(true);
        when(users.findForUpdate(14)).thenReturn(Optional.of(user));
        return user;
    }
    @Test void firstLoginSetsStaffIdentityAndNewPassword(){
        UserAccount u=pending();Role role=new Role("ADMIN","Admin");role.setId(2);
        when(roles.findById(2)).thenReturn(Optional.of(role));
        when(encoder.matches("Temp1234!xyz", "hash")).thenReturn(true);
        when(encoder.matches("NuovaPassword123", "hash")).thenReturn(false);
        when(encoder.encode("NuovaPassword123")).thenReturn("newHash");
        when(users.saveAndFlush(u)).thenReturn(u);
        var result=service().activateStaff(u," Anna "," Verdi "," ANNA@EXAMPLE.ORG ",
            "Temp1234!xyz","NuovaPassword123");
        assertSame(u,result);assertFalse(result.isStaffSetupRequired());
        assertEquals("Anna",result.getName());assertEquals("Verdi",result.getSurname());
        assertEquals("anna@example.org",result.getEmail());assertEquals("newHash",result.getPasswordHash());
    }
    @Test void normalUsersCannotActivateStaffAccounts(){
        UserAccount u=pending();Role role=new Role("USER","Giocatore");role.setId(2);
        when(roles.findById(2)).thenReturn(Optional.of(role));
        ResponseStatusException ex=assertThrows(ResponseStatusException.class,()->service().activateStaff(
            u,"Anna","Verdi","anna@example.org","Temp1234!xyz","NuovaPassword123"));
        assertEquals(HttpStatus.FORBIDDEN,ex.getStatusCode());verifyNoInteractions(encoder);
    }
    @Test void sessionBlocksBackofficeBeforeStaffSetup(){
        HttpServletRequest req=mock(HttpServletRequest.class);HttpSession session=mock(HttpSession.class);
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(SessionIdentityService.KEY)).thenReturn(14);
        UserAccount user=pending();when(users.findById(14)).thenReturn(Optional.of(user));
        when(session.getAttribute(SessionIdentityService.STAMP)).thenReturn(SessionIdentityService.stamp(user));
        when(req.getRequestURI()).thenReturn("/api/backoffice/me");
        var identity=new SessionIdentityService(users);
        ResponseStatusException ex=assertThrows(ResponseStatusException.class,()->identity.require(req));
        assertEquals(HttpStatus.FORBIDDEN,ex.getStatusCode());
        assertTrue(ex.getReason().startsWith("STAFF_SETUP_REQUIRED:"));
        when(req.getRequestURI()).thenReturn("/api/auth/me");assertSame(user,identity.require(req));
        when(req.getRequestURI()).thenReturn("/api/auth/staff/activate");assertSame(user,identity.require(req));
    }
    @Test void changedPasswordRevokesOldSession(){
        HttpServletRequest req=mock(HttpServletRequest.class);HttpSession session=mock(HttpSession.class);
        when(req.getSession(false)).thenReturn(session);
        UserAccount u=pending();when(session.getAttribute(SessionIdentityService.KEY)).thenReturn(u.getId());
        when(session.getAttribute(SessionIdentityService.STAMP)).thenReturn(SessionIdentityService.stamp(u));
        u.setPasswordHash("changed");when(users.findById(u.getId())).thenReturn(Optional.of(u));
        var ex=assertThrows(ResponseStatusException.class,()->new SessionIdentityService(users).require(req));
        assertEquals(HttpStatus.UNAUTHORIZED,ex.getStatusCode());verify(session).invalidate();
    }
}
