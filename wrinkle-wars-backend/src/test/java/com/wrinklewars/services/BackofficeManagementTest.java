package com.wrinklewars.services;
import com.wrinklewars.entities.*;
import jakarta.persistence.EntityManager;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
/** Checks staff hierarchy, self-benefit rules, input validation and rejection of generic writes before persistence. */
class BackofficeManagementTest {
 @Test void ownerMayManageAdminDeveloperAndUserButNeverOwner(){for(int r=0;r<3;r++)assertTrue(BackofficeManagementService.mayManage(3,r,false,true));assertFalse(BackofficeManagementService.mayManage(3,3,false,true));assertFalse(BackofficeManagementService.mayManage(3,0,true,true));}
 @Test void adminMayManageDeveloperAndUserButNotPeersOrOwner(){assertTrue(BackofficeManagementService.mayManage(2,1,false,true));assertTrue(BackofficeManagementService.mayManage(2,0,false,true));assertFalse(BackofficeManagementService.mayManage(2,2,false,true));assertFalse(BackofficeManagementService.mayManage(2,3,false,true));}
 @Test void developerMayAdjustPlayerCreditsButCannotChangeRoleOrAccountState(){assertTrue(BackofficeManagementService.mayManage(1,0,false,false));assertFalse(BackofficeManagementService.mayManage(1,0,false,true));assertFalse(BackofficeManagementService.mayManage(1,1,false,false));assertFalse(BackofficeManagementService.mayManage(0,0,false,false));}
 @Test void allStaffCanGrantOwnBenefitsWithoutBroadeningOtherPermissions(){
  for(int rank=0;rank<=3;rank++){assertEquals(rank>0,BackofficeManagementService.mayGrantBenefits(rank,rank,true));assertFalse(BackofficeManagementService.mayManage(rank,rank,true,false));assertFalse(BackofficeManagementService.mayManage(rank,rank,true,true));}
  for(int actor=0;actor<=3;actor++)for(int target=0;target<=3;target++)assertEquals(BackofficeManagementService.mayManage(actor,target,false,false),BackofficeManagementService.mayGrantBenefits(actor,target,false));
 }
 @Test void faqCategoriesRequireThreeNonBlankComponents(){
  assertEquals("Gioco | Mazzi | Regole",BackofficeManagementService.faqGroup(Map.of("group"," Gioco| Mazzi | Regole ")));
  for(String value:new String[]{"Gioco","Gioco | | Regole","Gioco | Mazzi | Regole | Extra","X".repeat(81)+" | Mazzi | Regole"})assertThrows(ResponseStatusException.class,()->BackofficeManagementService.faqGroup(Map.of("group",value)));
 }
 @Test void paginationAcceptsUiSizesAndRejectsOversizeOrNegativePage(){
  var sort=org.springframework.data.domain.Sort.unsorted();
  for(int size:new int[]{10,25,50,100})assertEquals(size,BackofficeQueryService.page(0,size,sort).getPageSize());
  assertThrows(ResponseStatusException.class,()->BackofficeQueryService.page(0,101,sort));
  assertThrows(ResponseStatusException.class,()->BackofficeQueryService.page(-1,25,sort));
  assertThrows(ResponseStatusException.class,()->BackofficeQueryService.page(0,0,sort));
 }
 @Test void imagesRequireHttpOrHttpsAndHost(){assertEquals("https://example.org/carta.png",BackofficeManagementService.image(Map.of("imageUrl","https://example.org/carta.png")));for(String s:new String[]{"","/image.png","javascript:alert(1)","https:///x","https://user:pass@example.org/x","data:image/png;base64,abc"})assertThrows(ResponseStatusException.class,()->BackofficeManagementService.image(Map.of("imageUrl",s)));}
 @Test void numbersRejectDecimalsAndOutOfRange(){assertEquals(5,BackofficeManagementService.integer(Map.of("atk","5"),"atk",2,7));for(Object x:new Object[]{0,8,"2.5","foo","99999999999"})assertThrows(ResponseStatusException.class,()->BackofficeManagementService.integer(Map.of("atk",x),"atk",2,7));}
 @Test void genericWritesNeverReachPersistence(){EntityManager em=mock(EntityManager.class);BackofficeArchiveService archive=new BackofficeArchiveService(em,mock(AuditTrailService.class),mock(AccountService.class));assertThrows(ResponseStatusException.class,()->archive.create("cards",Map.of(),1));assertThrows(ResponseStatusException.class,()->archive.update("users","1",Map.of("roleId",3),1));assertThrows(ResponseStatusException.class,()->archive.delete("challenges","1",1));verifyNoInteractions(em);}
}
