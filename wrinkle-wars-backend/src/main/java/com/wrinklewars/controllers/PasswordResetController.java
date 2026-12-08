package com.wrinklewars.controllers;
import com.wrinklewars.dto.PlayerApiContracts.MessageResponse;

import com.wrinklewars.services.PasswordResetDispatcher;
import com.wrinklewars.services.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.wrinklewars.security.RecoveryClientAddress;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Public recovery endpoints; existing session-backed CSRF protection applies to both POST requests. */
@RestController
@RequestMapping("/api/auth")
public class PasswordResetController {
    public record ForgotRequest(@NotBlank @Email @Size(max=254) String email) {}
    public record ResetRequest(@NotBlank @Size(min=43,max=43) String token,
                               @NotBlank @Size(min=8,max=72)
                               @io.swagger.v3.oas.annotations.media.Schema(description="At least 8 characters; at most 72 UTF-8 bytes") String newPassword) {}
    private final PasswordResetDispatcher dispatcher;
    private final PasswordResetService resets;
    private final RecoveryClientAddress addresses;
    public PasswordResetController(PasswordResetDispatcher dispatcher, PasswordResetService resets, RecoveryClientAddress addresses) {
        this.dispatcher = dispatcher; this.resets = resets; this.addresses = addresses;
    }
    /** Returns the same response for eligible, unknown and unavailable accounts. */
    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse forgot(@Valid @RequestBody ForgotRequest body, HttpServletRequest req) {
        dispatcher.request(body.email(), addresses.resolve(req));
        return new MessageResponse("Se l'account è idoneo, riceverai un'email di recupero.");
    }
    /** Consumes the single-use token without authenticating the caller automatically. */
    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody ResetRequest body, HttpServletRequest req) {
        dispatcher.limitReset(addresses.resolve(req));
        resets.reset(body.token(), body.newPassword());
    }
}
