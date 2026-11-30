package com.wrinklewars.controllers;
import com.wrinklewars.security.BackofficeAuthorizationService;
import com.wrinklewars.services.BackofficeQueryService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/backoffice")
public class BackofficeController {
 private final BackofficeAuthorizationService access;
 private final BackofficeQueryService queries;
 public BackofficeController(BackofficeAuthorizationService access,BackofficeQueryService queries){
  this.access=access;this.queries=queries;
 }
 @GetMapping("/dashboard") public Map<String,Long> dashboard(HttpServletRequest req){access.require(req);return queries.dashboard();}
}
