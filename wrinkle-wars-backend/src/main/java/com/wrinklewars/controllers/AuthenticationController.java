package com.wrinklewars.controllers;
import static com.wrinklewars.dto.PlayerApiContracts.*;
import com.wrinklewars.security.*;
import com.wrinklewars.dto.*;
import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.services.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Exposes authentication, registration, staff onboarding and session management endpoints.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {
    private final AuthService auth;
    private final SessionIdentityService sessionIdentity;
    public AuthenticationController(AuthService auth,SessionIdentityService sessionIdentity) {this.auth=auth;this.sessionIdentity=sessionIdentity;}
    /**
     * Returns the session-backed CSRF token for subsequent protected requests.
     */
    @GetMapping("/csrf")
    public CsrfResponse csrf(jakarta.servlet.http.HttpServletRequest request) {
        org.springframework.security.web.csrf.CsrfToken token =
            (org.springframework.security.web.csrf.CsrfToken)request.getAttribute("_csrf");
        return new CsrfResponse(token.getToken());
    }
    /**
     * Registers a player and establishes the authenticated session.
     */
    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegistrationRequest payload,HttpServletRequest req) {
        UserAccount user=auth.register(payload.email(),payload.displayName(),payload.name(),payload.surname(),payload.password());
        login(req,user);return AuthResponse.from(user);
    }
    /**
     * Authenticates credentials and establishes the session identity.
     */
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest payload,HttpServletRequest req) {
        UserAccount user=auth.authenticate(payload.email(),payload.password());
        login(req,user);return AuthResponse.from(user);
    }
    /**
     * Completes required staff onboarding and refreshes the session identity.
     */
    @PostMapping("/staff/activate")
    public AuthResponse activateStaff(@RequestBody StaffActivationRequest data,HttpServletRequest req) {
        UserAccount updated=auth.activateStaff(sessionIdentity.require(req),data.name(),data.surname(),
            data.email(),data.currentPassword(),data.newPassword());
        SessionIdentityService.bind(req,updated);
        sessionIdentity.recordPresence(req,updated);
        return AuthResponse.from(updated);
    }
    @GetMapping("/me")
    public AuthResponse me(HttpServletRequest request) {return AuthResponse.from(sessionIdentity.require(request));}
    /**
     * Invalidates the current HTTP session if one exists.
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {HttpSession session=request.getSession(false); if(session!=null)session.invalidate();}
    /**
     * Authenticates credentials and establishes the session identity.
     */
    private void login(HttpServletRequest req,UserAccount user) {
        SessionIdentityService.bind(req,user);
        sessionIdentity.recordPresence(req,user);
    }
}
