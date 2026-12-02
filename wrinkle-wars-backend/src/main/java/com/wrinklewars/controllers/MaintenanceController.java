package com.wrinklewars.controllers;
import com.wrinklewars.security.BackofficeAuthorizationService;
import com.wrinklewars.services.MaintenanceService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController
public class MaintenanceController {
    private final MaintenanceService service;private final BackofficeAuthorizationService access;
    public MaintenanceController(MaintenanceService service,BackofficeAuthorizationService access){this.service=service;this.access=access;}
    private int manager(HttpServletRequest req){var u=access.require(req);if(!Set.of("OWNER","ADMIN").contains(access.role(u)))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Manutenzione riservata a Owner e Admin");return u.getId();}
    @GetMapping("/api/public/maintenance") public Map<String,Object> publicStatus(){return service.status();}
    @PutMapping("/api/backoffice/maintenance") public Map<String,Object> schedule(@RequestBody Map<String,Object> data,HttpServletRequest req){return service.schedule(manager(req),data);}
    @DeleteMapping("/api/backoffice/maintenance") @ResponseStatus(HttpStatus.NO_CONTENT) public void cancel(HttpServletRequest req){service.cancel(manager(req));}
}
