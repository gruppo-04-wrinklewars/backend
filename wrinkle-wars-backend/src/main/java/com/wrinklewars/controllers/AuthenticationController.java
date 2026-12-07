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

/** Exposes authentication, registration, staff onboarding and session management endpoints. */
@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {
    private final AuthService auth;
    private final SessionIdentityService sessionIdentity;
    private final RememberMeHttp remembered;
    public AuthenticationController(AuthService auth,SessionIdentityService sessionIdentity,RememberMeHttp remembered) {
        this.auth=auth;this.sessionIdentity=sessionIdentity;this.remembered=remembered;
    }
    /** Returns the session-backed CSRF token without restoring a remembered identity. */
    @GetMapping("/csrf")
    public CsrfResponse csrf(HttpServletRequest request) {
        org.springframework.security.web.csrf.CsrfToken token =
            (org.springframework.security.web.csrf.CsrfToken)request.getAttribute("_csrf");
        return new CsrfResponse(token.getToken());
    }
    /** Registers a player and establishes a non-persistent authenticated session. */
    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegistrationRequest payload,HttpServletRequest req,HttpServletResponse res) {
        UserAccount user=auth.register(payload.email(),payload.displayName(),payload.name(),payload.surname(),payload.password());
        remembered.start(req,res,user,false);sessionIdentity.recordPresence(req,user);return AuthResponse.from(user);
    }
    /** Authenticates credentials and optionally remembers this player device. */
    @io.swagger.v3.oas.annotations.Operation(summary="Password login",description="Optional rememberMe defaults to false. Only USER accounts can receive a 30-day HttpOnly remembered-device cookie. The response JSON is unchanged. CSRF is required.")
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest payload,HttpServletRequest req,HttpServletResponse res) {
        UserAccount user=auth.authenticate(payload.email(),payload.password());
        remembered.start(req,res,user,payload.rememberMe());sessionIdentity.recordPresence(req,user);return AuthResponse.from(user);
    }
    /** Completes required staff onboarding and refreshes the session identity. */
    @PostMapping("/staff/activate")
    public AuthResponse activateStaff(@RequestBody StaffActivationRequest data,HttpServletRequest req) {
        UserAccount updated=auth.activateStaff(sessionIdentity.require(req),data.name(),data.surname(),
            data.email(),data.currentPassword(),data.newPassword());
        SessionIdentityService.bind(req,updated);
        sessionIdentity.recordPresence(req,updated);
        return AuthResponse.from(updated);
    }
    @io.swagger.v3.oas.annotations.Operation(summary="Current identity",description="Restores a valid remembered player device when the ordinary session is missing. Invalid or revoked sessions return an authentication error.")
    @GetMapping("/me")
    public AuthResponse me(HttpServletRequest request) {return AuthResponse.from(sessionIdentity.require(request));}
    /** Invalidates this session and revokes this device only, including cookie-only logout. */
    @io.swagger.v3.oas.annotations.Operation(summary="Logout current device",description="Requires session CSRF even when only a remembered cookie is present. Revokes the device and clears its cookie without restoring an identity.")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request,HttpServletResponse response) {remembered.logout(request,response);}
}
