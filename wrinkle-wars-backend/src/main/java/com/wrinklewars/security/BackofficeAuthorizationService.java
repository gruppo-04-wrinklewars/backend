package com.wrinklewars.security;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.RoleRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
/** Resolve the role from the database for every call; never trust the browser. */
@Component public class BackofficeAuthorizationService {
 private final SessionIdentityService sessionIdentity; private final RoleRepository roles;
 public BackofficeAuthorizationService(SessionIdentityService sessionIdentity,RoleRepository roles){this.sessionIdentity=sessionIdentity;this.roles=roles;}
 /**
  * Requires a valid authenticated session and a current ADMIN, OWNER or DEVELOPER role.
  * Rejects non-staff accounts with HTTP 403; finer permissions are enforced by callers.
  */
 public UserAccount require(HttpServletRequest req){
  UserAccount u=sessionIdentity.require(req);
  String role=roles.findById(u.getRoleId()).map(Role::getName).orElse("").toUpperCase(Locale.ROOT);
  if(!Set.of("ADMIN","OWNER","DEVELOPER").contains(role))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Backoffice riservato");
  return u;
 }
 /** Returns the current database role name, or an empty string if the role is missing. */
 public String role(UserAccount u){return roles.findById(u.getRoleId()).map(Role::getName).orElse("");}
}
