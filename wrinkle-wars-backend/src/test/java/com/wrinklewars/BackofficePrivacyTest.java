package com.wrinklewars;
import com.wrinklewars.security.*;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Checks backoffice access for ordinary players and authorized staff roles. */
class BackofficePrivacyTest {
 @Test void normalUserCannotAccessBackoffice(){
  SessionIdentityService identity=mock(SessionIdentityService.class);
  RoleRepository roles=mock(RoleRepository.class);
  HttpServletRequest request=mock(HttpServletRequest.class);
  var u=new UserAccount("test","test@example.org","hash",1);u.setId(9);
  when(identity.require(request)).thenReturn(u);
  var r=new Role("USER","Direttore");r.setId(1);
  when(roles.findById(1)).thenReturn(Optional.of(r));
  var access=new BackofficeAuthorizationService(identity,roles);
  var ex=assertThrows(ResponseStatusException.class,()->access.require(request));
  assertEquals(403,ex.getStatusCode().value());
 }
 @Test void adminCanAccessBackoffice(){
  SessionIdentityService identity=mock(SessionIdentityService.class);
  RoleRepository roles=mock(RoleRepository.class);
  HttpServletRequest request=mock(HttpServletRequest.class);
  var u=new UserAccount("admin","admin@example.org","hash",2);u.setId(10);
  when(identity.require(request)).thenReturn(u);
  var r=new Role("ADMIN","Amministratore");r.setId(2);
  when(roles.findById(2)).thenReturn(Optional.of(r));
  assertEquals(u,new BackofficeAuthorizationService(identity,roles).require(request));
 }
 @Test void developerRoleCanAccessBackoffice(){
  SessionIdentityService identity=mock(SessionIdentityService.class);
  RoleRepository roles=mock(RoleRepository.class);
  HttpServletRequest request=mock(HttpServletRequest.class);
  var u=new UserAccount("dev","dev@example.org","hash",3);
  when(identity.require(request)).thenReturn(u);
  var r=new Role("DEVELOPER","Sviluppatore");r.setId(3);
  when(roles.findById(3)).thenReturn(Optional.of(r));
  assertSame(u,new BackofficeAuthorizationService(identity,roles).require(request));
 }
}
