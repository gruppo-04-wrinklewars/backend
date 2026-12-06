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
    @GetMapping("/api/public/maintenance") public MaintenanceResponse publicStatus(){return MaintenanceResponse.from(service.status());}
    /**
     * Schedules maintenance after checking the caller's administrative role.
     */
    @PutMapping("/api/backoffice/maintenance") public MaintenanceResponse schedule(@RequestBody MaintenanceScheduleRequest data,HttpServletRequest req){return MaintenanceResponse.from(service.schedule(manager(req),data.values()));}
    /**
     * Cancels maintenance after checking the caller's administrative role.
     */
    @DeleteMapping("/api/backoffice/maintenance") @ResponseStatus(HttpStatus.NO_CONTENT) public void cancel(HttpServletRequest req){service.cancel(manager(req));}
}
