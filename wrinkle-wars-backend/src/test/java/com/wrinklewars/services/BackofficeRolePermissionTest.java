package com.wrinklewars.services;

import com.wrinklewars.entities.Role;
import com.wrinklewars.entities.UserAccount;
import jakarta.persistence.EntityManager;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Checks role hierarchy and linked-record scope, including rejection of password edits. */
class BackofficeRolePermissionTest {
 private final EntityManager em=mock(EntityManager.class);
 private final BackofficeArchiveService archive=new BackofficeArchiveService(
     em,mock(AuditTrailService.class),mock(AccountService.class));
 private UserAccount user(int id,int role){
   UserAccount u=new UserAccount("staff"+id,"staff"+id+"@example.com","hash",role);
   u.setId(id);return u;
 }
 private void setup(){
   when(em.find(Role.class,1)).thenReturn(new Role("OWNER","Owner"));
   when(em.find(Role.class,2)).thenReturn(new Role("ADMIN","Admin"));
   when(em.find(Role.class,3)).thenReturn(new Role("DEVELOPER","Developer"));
   when(em.find(Role.class,4)).thenReturn(new Role("USER","User"));
   when(em.find(UserAccount.class,10)).thenReturn(user(10,1));
   when(em.find(UserAccount.class,20)).thenReturn(user(20,2));
   when(em.find(UserAccount.class,30)).thenReturn(user(30,3));
 }
 @Test void ownerCanManageLowerRolesButNotOwner(){
   setup();
   assertThrows(ResponseStatusException.class,()->archive.requireUserPermission(10,user(40,1),null));
   assertDoesNotThrow(()->archive.requireUserPermission(10,user(41,2),null));
 }
 @Test void adminCannotChangeOwnerOrPromoteToOwner(){
   setup();
   assertThrows(ResponseStatusException.class,()->archive.requireUserPermission(20,user(40,1),null));
   assertThrows(ResponseStatusException.class,()->archive.requireUserPermission(20,user(41,4),1));
   assertDoesNotThrow(()->archive.requireUserPermission(20,user(42,3),null));
 }
 @Test void developerCannotChangeAdminOrOwnerOrGrantThoseRoles(){
   setup();
   assertThrows(ResponseStatusException.class,()->archive.requireUserPermission(30,user(40,1),null));
   assertThrows(ResponseStatusException.class,()->archive.requireUserPermission(30,user(41,2),null));
   assertThrows(ResponseStatusException.class,()->archive.requireUserPermission(30,user(42,4),2));
   assertDoesNotThrow(()->archive.requireUserPermission(30,user(43,4),null));
 }
 @Test void linkedRecordsFollowTheSameRoleHierarchy(){
   setup();
   when(em.find(UserAccount.class,40)).thenReturn(user(40,1));
   when(em.find(UserAccount.class,41)).thenReturn(user(41,2));
   assertThrows(ResponseStatusException.class,()->archive.requireUserScope(20,40));
   assertThrows(ResponseStatusException.class,()->archive.requireUserScope(30,41));
   assertDoesNotThrow(()->archive.requireUserScope(10,40));
   assertDoesNotThrow(()->archive.requireUserScope(20,41));
 }
 @Test void adminEditorRejectsAllPasswordFields(){
   assertThrows(ResponseStatusException.class,()->archive.forbidPasswords(Map.of("newPassword","hidden")));
   assertThrows(ResponseStatusException.class,()->archive.forbidPasswords(Map.of("passwordHash","hash")));
   assertDoesNotThrow(()->archive.forbidPasswords(Map.of("name","Nuovo nome")));
 }
}
