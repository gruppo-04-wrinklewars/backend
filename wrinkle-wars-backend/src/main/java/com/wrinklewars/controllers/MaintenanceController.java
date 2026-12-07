package com.wrinklewars.controllers;
import static com.wrinklewars.dto.PlayerApiContracts.*;
import com.wrinklewars.security.BackofficeAuthorizationService;
import com.wrinklewars.services.MaintenanceService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
/**
 * Exposes public maintenance status and restricts scheduling and cancellation to Owner and Admin roles.
 */
@RestController
public class MaintenanceController {
    private final MaintenanceService service;private final BackofficeAuthorizationService access;
    public MaintenanceController(MaintenanceService service,BackofficeAuthorizationService access){this.service=service;this.access=access;}
    /**
     * Resolves the authenticated staff member and restricts maintenance writes to Owner and Admin.
     */
    private int manager(HttpServletRequest req){var u=access.require(req);if(!Set.of("OWNER","ADMIN").contains(access.role(u)))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Manutenzione riservata a Owner e Admin");return u.getId();}
    /**
     * Returns the current maintenance state without requiring authentication.
     */
    @io.swagger.v3.oas.annotations.Operation(summary="Read maintenance status",description="Public. No window: active and scheduled are false and metadata is omitted. Future window: scheduled=true. Active window: start inclusive, end exclusive. Expired window retains metadata until cancelled or replaced.")
    @GetMapping("/api/public/maintenance") public MaintenanceResponse publicStatus(){return MaintenanceResponse.from(service.status());}
    /**
     * Schedules maintenance after checking the caller's administrative role.
     */
    @io.swagger.v3.oas.annotations.Operation(summary="Schedule or replace maintenance",description="Owner or Admin only, with CSRF. Omitted start means now; end must follow start and now. Nonblank message of at most 500 characters. Available during maintenance.")
    @PutMapping("/api/backoffice/maintenance") public MaintenanceResponse schedule(@RequestBody MaintenanceScheduleRequest data,HttpServletRequest req){return MaintenanceResponse.from(service.schedule(manager(req),data.values()));}
    /**
     * Cancels maintenance after checking the caller's administrative role.
     */
    @io.swagger.v3.oas.annotations.Operation(summary="Cancel maintenance",description="Owner or Admin only, with CSRF. Removes the window; safe to repeat. Returns 204 without a body, including during maintenance.")
    @DeleteMapping("/api/backoffice/maintenance") @ResponseStatus(HttpStatus.NO_CONTENT) public void cancel(HttpServletRequest req){service.cancel(manager(req));}
}
