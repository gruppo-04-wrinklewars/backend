package com.wrinklewars;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.AuthService;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

/** Verifies staff setup, current roles, archive write denial, ticket payloads and audit/export contracts. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class BackofficeSafetyHttpPostgresTest {
    private static final String BO="/api/backoffice";
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired BackofficeAuditLogRepository audit;
    @Autowired CardPackRepository packs;
    @Autowired PackPurchaseRepository purchases;
    @Autowired ObjectMapper json;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(String role){String k="be93b_"+UUID.randomUUID().toString().replace("-","");var u=auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");u.setRoleId(roles.findByNameIgnoreCase(role).orElseThrow().getId());return users.saveAndFlush(u);}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private ResultActions problem(ResultActions r,int code)throws Exception{return r.andExpect(status().is(code)).andExpect(content().contentTypeCompatibleWith("application/problem+json")).andExpect(jsonPath("$.status").value(code));}
    private JsonNode tree(ResultActions r)throws Exception{return json.readTree(r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    private String body(Object o)throws Exception{return json.writeValueAsString(o);}
    private long ticket(UserAccount u)throws Exception{return tree(mvc.perform(post("/api/support/messages").session(session(u)).with(csrf()).contentType("application/json").content(body(Map.of("type","SUPPORT","subject","Synthetic ticket","message","Synthetic ticket body"))))).path("ticketId").asLong();}
    private JsonNode ticketRow(MockHttpSession s,long id)throws Exception{var rows=tree(mvc.perform(get(BO+"/tickets").session(s)));for(var x:rows)if(x.path("id").asLong()==id)return x;throw new AssertionError("Missing ticket "+id);}
    private JsonNode auditPage(MockHttpSession s,int actor,String action,String table,String record)throws Exception{return tree(mvc.perform(get(BO+"/audit/page").session(s).param("actor",String.valueOf(actor)).param("action",action).param("table",table).param("record",record)));}
    @Test void readRoutesRequireCurrentStaffAndCompletedSetup()throws Exception{
        var ordinary=session(player("USER"));var pending=player("ADMIN");pending.setStaffSetupRequired(true);users.saveAndFlush(pending);var setup=session(pending);
        for(String path:List.of("/me","/dashboard","/tables","/data/users","/tickets","/tickets/page","/audit","/audit/page","/audit/export","/export/statistics")){
            problem(mvc.perform(get(BO+path)),401);problem(mvc.perform(get(BO+path).session(ordinary)),403);problem(mvc.perform(get(BO+path).session(setup)),403).andExpect(jsonPath("$.detail",containsString("STAFF_SETUP_REQUIRED")));
        }
        var target=player("USER");long before=audit.count();int balance=target.getCreditBalance();
        problem(mvc.perform(put(BO+"/users/"+target.getId()+"/credits").session(setup).with(csrf()).contentType("application/json").content("{\"amount\":10,\"reason\":\"Synthetic\"}")),403);
        assertEquals(balance,users.findById(target.getId()).orElseThrow().getCreditBalance());assertEquals(before,audit.count());
    }
    @Test void roleChangeRevokesOldSessionAndNewUserCannotAccessBackoffice()throws Exception{
        var dev=player("DEVELOPER");var previous=session(dev);var owner=session(player("OWNER"));mvc.perform(get(BO+"/me").session(previous)).andExpect(status().isOk());
        int userRole=roles.findByNameIgnoreCase("USER").orElseThrow().getId();mvc.perform(put(BO+"/users/"+dev.getId()+"/role").session(owner).with(csrf()).contentType("application/json").content(body(Map.of("roleId",userRole)))).andExpect(status().isOk());
        problem(mvc.perform(get(BO+"/me").session(previous)),401);assertTrue(previous.isInvalid());var changed=users.findById(dev.getId()).orElseThrow();assertEquals(userRole,changed.getRoleId());problem(mvc.perform(get(BO+"/me").session(session(changed))),403);
    }
    @Test void archiveMetadataCannotAuthorizeGenericWritesForAnyStaffRole()throws Exception{
        var target=player("USER");var pack=packs.findByName("MEMORIES").orElseThrow();long before=audit.count();int balance=target.getCreditBalance(),price=pack.getPriceCredits();
        for(String role:List.of("OWNER","ADMIN","DEVELOPER")){
            var s=session(player(role));var tables=tree(mvc.perform(get(BO+"/tables").session(s)));assertFalse(tables.isEmpty());for(var table:tables){assertTrue(table.path("readOnly").asBoolean());assertFalse(table.path("allowCreate").asBoolean());assertFalse(table.path("allowDelete").asBoolean());for(var field:table.path("fields"))assertFalse(field.path("editable").asBoolean());}
            for(String table:List.of("users","card_packs","elder_cards","challenges","trades","card_instances","deck_compositions","pack_purchases","credit_transactions","active_battles")){
                String path=BO+"/data/"+table;String id=table.equals("users")?target.getId().toString():table.equals("card_packs")?pack.getId().toString():"1";
                problem(mvc.perform(post(path).session(s).with(csrf()).contentType("application/json").content("{}")),403);
                problem(mvc.perform(put(path+"/"+id).session(s).with(csrf()).contentType("application/json").content("{\"active\":false,\"creditBalance\":999999}")),403);
                problem(mvc.perform(delete(path+"/"+id).session(s).with(csrf())),403);
            }
        }
        assertEquals(balance,users.findById(target.getId()).orElseThrow().getCreditBalance());assertEquals(price,packs.findById(pack.getId()).orElseThrow().getPriceCredits());assertEquals(before,audit.count());
    }
    @Test void dedicatedRestrictedOperationsCannotBeBypassedByDeveloperOrPeer()throws Exception{
        var dev=player("DEVELOPER");var admin=player("ADMIN");var peer=player("ADMIN");var target=player("USER");var s=session(dev);var a=session(admin);long before=audit.count();int role=target.getRoleId();
        problem(mvc.perform(put(BO+"/users/"+target.getId()+"/active").session(s).with(csrf()).contentType("application/json").content("{\"active\":false}")),403);
        problem(mvc.perform(delete(BO+"/users/"+target.getId()).session(s).with(csrf())),403);
        problem(mvc.perform(put(BO+"/users/"+target.getId()+"/role").session(a).with(csrf()).contentType("application/json").content(body(Map.of("roleId",admin.getRoleId())))),403);
        problem(mvc.perform(put(BO+"/users/"+peer.getId()+"/active").session(a).with(csrf()).contentType("application/json").content("{\"active\":false}")),403);
        problem(mvc.perform(delete(BO+"/users/"+admin.getId()).session(a).with(csrf())),403);
        assertTrue(users.findById(target.getId()).orElseThrow().isActive());assertEquals(role,users.findById(target.getId()).orElseThrow().getRoleId());assertTrue(users.findById(peer.getId()).orElseThrow().isActive());assertEquals(before,audit.count());
    }
    @Test void allowedStaffSelfBenefitsRemainAuditedAndCsrfProtected()throws Exception{
        var dev=player("DEVELOPER");var s=session(dev);int before=dev.getCreditBalance();int n=purchases.findByUserIdOrderByPurchasedAtDesc(dev.getId()).size();long logs=audit.count();var p=packs.findByName("MEMORIES").orElseThrow();String path=BO+"/users/"+dev.getId();String credits="{\"amount\":7,\"reason\":\"Synthetic self benefit\"}";
        problem(mvc.perform(put(path+"/credits").session(s).contentType("application/json").content(credits)),403);assertEquals(logs,audit.count());
        mvc.perform(put(path+"/credits").session(s).with(csrf()).contentType("application/json").content(credits)).andExpect(status().isOk()).andExpect(jsonPath("$.creditBalance").value(before+7));
        mvc.perform(post(path+"/gift").session(s).with(csrf()).contentType("application/json").content(body(Map.of("packId",p.getId(),"reason","Synthetic gift")))).andExpect(status().isNoContent()).andExpect(content().string(""));
        assertEquals(before+7,users.findById(dev.getId()).orElseThrow().getCreditBalance());assertEquals(n+1,purchases.findByUserIdOrderByPurchasedAtDesc(dev.getId()).size());assertEquals(logs+2,audit.count());
    }
    @Test void ticketReplyRejectsCoercedAndUnknownFieldsWithoutAuditOrMutation()throws Exception{
        var u=player("USER");long id=ticket(u);var s=session(player("ADMIN"));String path=BO+"/tickets/"+id+"/reply";long before=audit.count();var row=ticketRow(s,id);
        for(String invalid:List.of("{\"message\":123}","{\"message\":true}","{\"message\":[]}","{\"message\":{}}","{\"message\":null}","{}","{\"message\":\"Valid text\",\"authorId\":1}"))problem(mvc.perform(post(path).session(s).with(csrf()).contentType("application/json").content(invalid)),400);
        assertEquals(row,ticketRow(s,id));assertEquals(before,audit.count());mvc.perform(post(path).session(s).with(csrf()).contentType("application/json").content("{\"message\":\"Valid reply\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));assertEquals("Valid reply",ticketRow(s,id).path("replies").get(0).path("text").asText());assertEquals(before+1,audit.count());
    }
    @Test void ticketStatusRejectsMalformedPayloadAndPreservesHierarchy()throws Exception{
        var owner=player("OWNER");long id=ticket(owner);var s=session(owner);var dev=session(player("DEVELOPER"));String path=BO+"/tickets/"+id+"/status";long before=audit.count();var row=ticketRow(s,id);
        for(String invalid:List.of("{\"status\":1}","{\"status\":true}","{\"status\":null}","{}","{\"status\":\"RESOLVED\",\"userId\":1}","{\"status\":\"INVALID\"}"))problem(mvc.perform(patch(path).session(s).with(csrf()).contentType("application/json").content(invalid)),400);
        problem(mvc.perform(patch(path).session(dev).with(csrf()).contentType("application/json").content("{\"status\":\"RESOLVED\"}")),403);assertEquals(row,ticketRow(s,id));assertEquals(before,audit.count());
        mvc.perform(patch(path).session(s).with(csrf()).contentType("application/json").content("{\"status\":\"RESOLVED\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.id").value((int)id)).andExpect(jsonPath("$.status").value("RESOLVED"));assertEquals(before+1,audit.count());
    }
    @Test void archiveExportScopeIsStricterThanReadAndSuccessIsAudited()throws Exception{
        var dev=player("DEVELOPER");var peer=player("DEVELOPER");var u=player("USER");var s=session(dev);long before=audit.count();
        mvc.perform(get(BO+"/data/users").session(s).param("id",peer.getId().toString())).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].__canManage").value(false)).andExpect(jsonPath("$.items[0].__canGift").value(false));
        mvc.perform(get(BO+"/export/users").session(s).param("id",u.getId().toString())).andExpect(status().isOk()).andExpect(header().string("Cache-Control",containsString("no-store"))).andExpect(content().contentTypeCompatibleWith("text/csv")).andExpect(content().string(containsString(u.getUsername()))).andExpect(content().string(not(containsString(u.getEmail()))));
        mvc.perform(get(BO+"/export/users").session(s).param("id",peer.getId().toString())).andExpect(status().isOk()).andExpect(content().string(not(containsString(peer.getUsername()))));
        mvc.perform(get(BO+"/export/users").session(s).param("id",dev.getId().toString())).andExpect(status().isOk()).andExpect(content().string(containsString(dev.getUsername())));
        problem(mvc.perform(get(BO+"/export/users").session(s).param("passwordHash","test")),400);assertEquals(before+3,audit.count());assertEquals(3,auditPage(s,dev.getId(),"EXPORT","users","csv").path("total").asInt());
    }
    @Test void statisticsExportMatchesTypedDashboardDatesAndAuditFilter()throws Exception{
        var admin=player("ADMIN");var s=session(admin);var d=tree(mvc.perform(get(BO+"/dashboard").session(s).param("days","14")));assertEquals(14,d.path("days").size());long before=audit.count();
        String csv=mvc.perform(get(BO+"/export/statistics").session(s).param("days","14")).andExpect(status().isOk()).andExpect(header().string("Cache-Control",containsString("no-store"))).andExpect(content().contentTypeCompatibleWith("text/csv")).andReturn().getResponse().getContentAsString();
        var lines=csv.lines().toList();assertEquals(15,lines.size());for(int i=0;i<14;i++)assertTrue(lines.get(i+1).startsWith(d.path("days").get(i).path("date").asText()+","));
        problem(mvc.perform(get(BO+"/export/statistics").session(s).param("days","8")),400);problem(mvc.perform(get(BO+"/export/statistics").session(s).param("extra","1")),400);assertEquals(before+1,audit.count());
        var result=auditPage(s,admin.getId(),"EXPORT","statistics","csv");assertEquals(1,result.path("total").asInt());var item=result.path("items").get(0);assertEquals("EXPORT",item.path("action").asText());assertEquals("CSV",json.readTree(item.path("details").asText()).path("after").path("format").asText());
        mvc.perform(get(BO+"/audit/export").session(s).param("actor",admin.getId().toString()).param("action","EXPORT").param("table","statistics").param("record","csv")).andExpect(status().isOk()).andExpect(header().string("Cache-Control",containsString("no-store"))).andExpect(content().string(containsString("\"EXPORT\",\"statistics\",\"csv\"")));
        assertEquals(before+1,audit.count());
    }
    @Test void swaggerPreservesTypedTicketPayloadsAndErrorContracts()throws Exception{
        var spec=tree(mvc.perform(get("/v3/api-docs")));var schemas=spec.path("components").path("schemas");assertTrue(schemas.path("TicketReplyRequest").path("properties").has("message"));assertTrue(schemas.path("TicketStatusRequest").path("properties").has("status"));assertTrue(schemas.path("ArchivePage").path("properties").has("items"));
        var paths=spec.path("paths");for(var entry:Map.of(BO+"/tickets/{id}/reply","post",BO+"/tickets/{id}/status","patch",BO+"/export/{table}","get",BO+"/audit/export","get").entrySet())for(String code:List.of("400","401","403"))assertTrue(paths.path(entry.getKey()).path(entry.getValue()).path("responses").path(code).path("content").has("application/problem+json"),entry.getKey()+" "+code);
        for(var entry:Map.of(BO+"/data/{table}","post",BO+"/data/{table}/{id}","put").entrySet()){var r=paths.path(entry.getKey()).path(entry.getValue()).path("responses");assertTrue(r.has("403"));assertFalse(r.has("200"));}
    }
}
