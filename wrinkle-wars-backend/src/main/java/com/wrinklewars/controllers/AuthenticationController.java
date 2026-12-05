package com.wrinklewars.controllers;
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
    @GetMapping("/policy-version")
    public java.util.Map<String,String> policyVersion(){return java.util.Map.of("version",AuthService.PRIVACY_POLICY_VERSION);}
    /**
     * Returns the session-backed CSRF token for subsequent protected requests.
     */
    @GetMapping("/csrf")
    public java.util.Map<String,String> csrf(jakarta.servlet.http.HttpServletRequest request) {
        org.springframework.security.web.csrf.CsrfToken token =
            (org.springframework.security.web.csrf.CsrfToken)request.getAttribute("_csrf");
        return java.util.Map.of("token",token.getToken());
    }
    /**
     * Registers a player and establishes the authenticated session.
     */
    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegistrationRequest payload,HttpServletRequest req) {
        UserAccount user=auth.register(payload.email(),payload.displayName(),payload.name(),payload.surname(),payload.password(),
            payload.privacyRead(),payload.dataProcessingAccepted(),payload.policyVersion());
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
    public AuthResponse activateStaff(@RequestBody java.util.Map<String,String> data,HttpServletRequest req) {
        UserAccount updated=auth.activateStaff(sessionIdentity.require(req),data.get("name"),data.get("surname"),
            data.get("email"),data.get("currentPassword"),data.get("newPassword"));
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
