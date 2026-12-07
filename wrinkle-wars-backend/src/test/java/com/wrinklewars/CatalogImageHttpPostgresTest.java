package com.wrinklewars;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import com.wrinklewars.services.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.*;
import javax.imageio.ImageIO;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises real PostgreSQL image storage and HTTP contracts, with generated test artwork only. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class CatalogImageHttpPostgresTest {
    @Autowired WebApplicationContext context;
    @Autowired AuthService auth;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired ElderCardRepository elders;
    @Autowired ConsumableCardRepository consumables;
    @Autowired CardCatalogRepository cards;
    @Autowired CardPackRepository packs;
    @Autowired RarityCatalogRepository rarities;
    @Autowired FactionCatalogRepository factions;
    @Autowired PackPurchaseRepository purchases;
    @Autowired BackofficeAuditLogRepository audit;
    @Autowired BackofficeManagementService management;
    @Autowired EntityManager em;
    @Autowired EntityManagerFactory emf;
    @Autowired Environment env;
    @Autowired ObjectMapper json;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    private UserAccount player(String role){String k="be85_"+UUID.randomUUID().toString().replace("-","");var u=auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");u.setRoleId(roles.findByNameIgnoreCase(role).orElseThrow().getId());return users.saveAndFlush(u);}
    private MockHttpSession session(UserAccount u){var s=new MockHttpSession();s.setAttribute(SessionIdentityService.KEY,u.getId());s.setAttribute(SessionIdentityService.STAMP,SessionIdentityService.stamp(u));return s;}
    private MockHttpSession staff(){return session(player("DEVELOPER"));}
    private ElderCard elder(){return elders.findAll().getFirst();}
    private String cardPath(ElderCard e){return "/api/backoffice/catalog/elder_cards/"+e.getId()+"/image";}
    private String packPath(int id){return "/api/backoffice/packs/"+id+"/image";}
    private String publicCard(int id){return "/api/images/cards/"+id;}
    private String publicPack(int id){return "/api/images/packs/"+id;}
    private byte[] picture(String format,int w,int h,int color) throws Exception {
        var image=new BufferedImage(w,h,format.equals("jpeg")?BufferedImage.TYPE_INT_RGB:BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0,0,color);var out=new ByteArrayOutputStream();assertTrue(ImageIO.write(image,format,out));image.flush();return out.toByteArray();
    }
    private byte[] png() throws Exception {return picture("png",24,20,0xff336699);}
    private MockMultipartFile file(String type,byte[] bytes){return new MockMultipartFile("image","fixture.dat",type,bytes);}
    private ResultActions upload(String path,MockHttpSession s,String type,byte[] bytes) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT,path).file(file(type,bytes)).session(s).with(csrf()));
    }
    private void putImage(String path,MockHttpSession s,String type,byte[] bytes) throws Exception {upload(path,s,type,bytes).andExpect(status().isNoContent()).andExpect(content().string(""));}
    private ResultActions problem(ResultActions r,int statusCode) throws Exception {return r.andExpect(status().is(statusCode)).andExpect(content().contentTypeCompatibleWith("application/problem+json")).andExpect(jsonPath("$.status").value(statusCode)).andExpect(jsonPath("$.type").value("about:blank"));}
    @Test void missingImageReturns404AndLegacyExternalUrlIsNeverServed() throws Exception {
        var e=elder();var model=cards.findById(e.getCardId()).orElseThrow();model.setImageUrl("https://example.org/old.png");cards.saveAndFlush(model);
        problem(mvc.perform(get(publicCard(model.getId()))),404);
        mvc.perform(get("/api/cards/"+model.getId())).andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(nullValue()));
        problem(mvc.perform(get(publicPack(Integer.MAX_VALUE))),404);
    }
    @Test void cardUploadPreservesBytesAndConditionalGet() throws Exception {
        var e=elder();var bytes=png();var s=staff();String url=publicCard(e.getCardId());putImage(cardPath(e),s,"image/png",bytes);
        var r=mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("image/png")).andExpect(content().bytes(bytes)).andExpect(header().string("X-Content-Type-Options","nosniff")).andExpect(header().string("Cache-Control",containsString("no-cache"))).andExpect(header().string("Cache-Control",containsString("public"))).andReturn();
        String etag=r.getResponse().getHeader("ETag");assertNotNull(etag);assertTrue(etag.matches("\"[0-9a-f]{64}\""));
        mvc.perform(get(url).header("If-None-Match","\"different\", W/"+etag)).andExpect(status().isNotModified()).andExpect(content().string("")).andExpect(header().string("ETag",etag));
        mvc.perform(get("/api/cards/"+e.getCardId())).andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(url));
        assertArrayEquals(bytes,em.find(CardImage.class,e.getCardId()).getImageData());
    }
    @Test void replacementChangesEtagAndDeleteIsIdempotent() throws Exception {
        var e=elder();var s=staff();String path=cardPath(e),url=publicCard(e.getCardId());putImage(path,s,"image/png",png());
        String old=mvc.perform(get(url)).andReturn().getResponse().getHeader("ETag");var bytes=picture("jpeg",24,20,0xffe6ab44);putImage(path,s,"image/jpeg",bytes);
        var r=mvc.perform(get(url).header("If-None-Match",old)).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("image/jpeg")).andExpect(content().bytes(bytes)).andReturn();assertNotEquals(old,r.getResponse().getHeader("ETag"));
        for(int i=0;i<2;i++)mvc.perform(delete(path).session(s).with(csrf())).andExpect(status().isNoContent()).andExpect(content().string(""));
        problem(mvc.perform(get(url).header("If-None-Match",old)),404);
        mvc.perform(get("/api/cards/"+e.getCardId())).andExpect(jsonPath("$.imageUrl").value(nullValue()));
        assertNull(em.find(CardImage.class,e.getCardId()));
    }
    @Test void realWebpDecodesAndConsumableUsesGlobalModelId() throws Exception {
        var c=consumables.findAll().getFirst();var bytes=Base64.getDecoder().decode("UklGRh4AAABXRUJQVlA4TBEAAAAvF8AEEAdQrY4Ur76BiOh/AAA=");
        var decoded=ImageIO.read(new java.io.ByteArrayInputStream(bytes));assertNotNull(decoded);assertEquals(24,decoded.getWidth());assertEquals(20,decoded.getHeight());decoded.flush();
        putImage("/api/backoffice/catalog/consumable_cards/"+c.getId()+"/image",staff(),"image/webp",bytes);
        mvc.perform(get(publicCard(c.getCardId()))).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("image/webp")).andExpect(content().bytes(bytes));
        assertEquals("image/webp",em.find(CardImage.class,c.getCardId()).getImageType());
    }
    @Test void packUrlsReachShopPurchasesInventoryAndDeletion() throws Exception {
        var p=packs.findByName("MEMORIES").orElseThrow();var s=staff();String url=publicPack(p.getId());var bytes=png();putImage(packPath(p.getId()),s,"image/png",bytes);
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().bytes(bytes));
        mvc.perform(get("/api/packs")).andExpect(jsonPath("$[?(@.code == 'MEMORIES')].imageUrl",hasItem(url)));
        var u=player("USER");u.setCreditBalance(100);users.saveAndFlush(u);var user=session(u);
        mvc.perform(post("/api/packs/"+p.getId()+"/buy").session(user).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(url));
        mvc.perform(get("/api/inventory/packs").session(user)).andExpect(status().isOk()).andExpect(jsonPath("$[*].imageUrl",everyItem(is(url))));
        mvc.perform(delete(packPath(p.getId())).session(s).with(csrf())).andExpect(status().isNoContent());problem(mvc.perform(get(url)),404);
    }
    @Test void openingReturnsCurrentImageUrlsNotLegacyLinks() throws Exception {
        // Every active elder receives identical synthetic artwork only inside this rolled-back test.
        byte[] bytes=png();for(var e:elders.findAll())if(e.isActive())em.persist(new CardImage(e.getCardId(),bytes,"image/png"));em.flush();
        var u=player("USER");long id=purchases.findByUserIdOrderByPurchasedAtDesc(u.getId()).getFirst().getId();
        var r=mvc.perform(post("/api/inventory/packs/"+id+"/open").session(session(u)).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$",hasSize(5))).andReturn();
        for(var c:json.readTree(r.getResponse().getContentAsString()))assertEquals(publicCard(c.path("id").asInt()),c.path("imageUrl").asText());
    }
    @Test void anonymousPlayerAndMissingCsrfCannotMutate() throws Exception {
        var e=elder();String path=cardPath(e);byte[] bytes=png();
        problem(mvc.perform(multipart(HttpMethod.PUT,path).file(file("image/png",bytes)).with(csrf())),401);
        problem(upload(path,session(player("USER")),"image/png",bytes),403);
        var s=staff();problem(mvc.perform(multipart(HttpMethod.PUT,path).file(file("image/png",bytes)).session(s)),403);
        problem(mvc.perform(delete(path).session(session(player("USER"))).with(csrf())),403);assertNull(em.find(CardImage.class,e.getCardId()));
    }
    @Test void invalidFormatMimeCorruptionDimensionsAndMissingPartRejected() throws Exception {
        var s=staff();String path=cardPath(elder());var bytes=png();
        problem(upload(path,s,"image/png","<svg onload='alert(1)'/>".getBytes(java.nio.charset.StandardCharsets.UTF_8)),415);
        problem(upload(path,s,"image/jpeg",bytes),415);
        var corrupt=bytes.clone();corrupt[corrupt.length-1]^=1;problem(upload(path,s,"image/png",corrupt),400);
        problem(upload(path,s,"image/png",picture("png",15,20,0)),400);
        problem(upload(path,s,"image/png",picture("png",4001,20,0)),400);
        problem(mvc.perform(multipart(HttpMethod.PUT,path).session(s).with(csrf())),400);
    }
    @Test void uploadLimitAndAvatarLimitAreIndependent() throws Exception {
        assertEquals("10MB",env.getProperty("spring.servlet.multipart.max-file-size"));assertEquals("12MB",env.getProperty("spring.servlet.multipart.max-request-size"));
        problem(upload(cardPath(elder()),staff(),"image/png",new byte[10*1024*1024+1]),413);
        var avatar=new MockMultipartFile("avatar","large.png","image/png",new byte[2*1024*1024+1]);
        problem(mvc.perform(multipart("/api/profile/avatar").file(avatar).session(session(player("USER"))).with(csrf())),400);
    }
    @Test void createsCardAndPackWithoutLegacyUrl() throws Exception {
        var s=staff();var r=rarities.findByNameIgnoreCase("PORCELAIN").orElseThrow();var f=factions.findAll().getFirst();String key="BE85_"+UUID.randomUUID().toString().replace("-","").toUpperCase(Locale.ROOT);
        var card=Map.of("name",key,"rarityId",r.getId(),"factionId",f.getId(),"atk",r.getAtkMax(),"hp",r.getHpMax(),"active",false);
        mvc.perform(post("/api/backoffice/catalog/elder_cards").session(s).with(csrf()).contentType("application/json").content(json.writeValueAsString(card))).andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(nullValue()));
        var pack=Map.of("name",key,"mode","BASE","priceCredits",20,"quantities",Map.of(r.getId().toString(),5),"active",false);
        mvc.perform(post("/api/backoffice/packs").session(s).with(csrf()).contentType("application/json").content(json.writeValueAsString(pack))).andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(nullValue()));
    }
    @Test void archiveAndAuditDoNotExposeBinaryOrExternalUrl() throws Exception {
        var e=elder();var staff=player("ADMIN");var s=session(staff);putImage(cardPath(e),s,"image/png",png());
        mvc.perform(get("/api/backoffice/data/elder_cards").param("id",e.getId().toString()).session(s)).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].imageUrl").value(publicCard(e.getCardId()))).andExpect(jsonPath("$.items[0].imageData").doesNotExist());
        problem(mvc.perform(get("/api/backoffice/data/card_images").session(s)),403);
        var log=audit.findAll().stream().filter(a->"card_images".equals(a.getTableName())&&String.valueOf(e.getCardId()).equals(a.getRecordId())&&staff.getId().equals(a.getOperatorId())).findFirst().orElseThrow();
        var after=json.readTree(log.getDetails()).path("after");assertTrue(after.has("sha256"));assertTrue(after.has("sizeBytes"));assertFalse(after.has("imageData"));assertFalse(after.has("bytes"));
    }
    @Test void catalogQueriesDoNotLoadBinaryEntities() throws Exception {
        var e=elder();var p=packs.findByName("MEMORIES").orElseThrow();var s=staff();putImage(cardPath(e),s,"image/png",png());putImage(packPath(p.getId()),s,"image/png",png());em.flush();em.clear();
        var statistics=emf.unwrap(SessionFactory.class).getStatistics();boolean was=statistics.isStatisticsEnabled();statistics.setStatisticsEnabled(true);statistics.clear();
        try {
            mvc.perform(get("/api/cards")).andExpect(status().isOk());mvc.perform(get("/api/cards/"+e.getCardId())).andExpect(status().isOk());mvc.perform(get("/api/packs")).andExpect(status().isOk());
            assertEquals(0,statistics.getEntityStatistics(CardImage.class.getName()).getLoadCount());assertEquals(0,statistics.getEntityStatistics(PackImage.class.getName()).getLoadCount());
        } finally {statistics.setStatisticsEnabled(was);statistics.clear();}
    }
    @Test void primaryForeignKeysCascadeWithParentDeletion() throws Exception {
        var e=elder();var original=cards.findById(e.getCardId()).orElseThrow();var c=new CardCatalog("BE85 FK fixture",null,null,null,original.getCardTypeId(),null,null);em.persist(c);em.flush();int cardId=c.getId();em.persist(new CardImage(cardId,png(),"image/png"));
        var existing=packs.findByName("MEMORIES").orElseThrow();var p=new CardPack("BE85_FK_FIXTURE",null,1,existing.getGameModeId());em.persist(p);em.flush();int packId=p.getId();em.persist(new PackImage(packId,png(),"image/png"));em.flush();em.clear();
        assertEquals(1,em.createNativeQuery("delete from cards where id = :id").setParameter("id",cardId).executeUpdate());assertEquals(1,em.createNativeQuery("delete from card_packs where id = :id").setParameter("id",packId).executeUpdate());
        assertNull(em.find(CardImage.class,cardId));assertNull(em.find(PackImage.class,packId));
    }
    @Test void generatedOpenApiDocumentsBinaryAndMultipartContracts() throws Exception {
        var r=mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();var spec=json.readTree(r.getResponse().getContentAsString());var paths=spec.path("paths");
        var get=paths.path("/api/images/cards/{id}").path("get").path("responses");assertTrue(get.path("200").path("content").has("image/png"));assertTrue(get.path("200").path("content").has("image/webp"));assertFalse(get.path("304").has("content"));
        var put=paths.path("/api/backoffice/catalog/{kind}/{id}/image").path("put");assertTrue(put.path("requestBody").path("content").has("multipart/form-data"));assertTrue(put.path("responses").path("413").path("content").has("application/problem+json"));assertFalse(put.path("responses").path("204").has("content"));
    }
}
