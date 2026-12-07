package com.wrinklewars;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import jakarta.persistence.EntityManager;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the bundled seed against disposable PostgreSQL using only synthetic raster files. */
@SpringBootTest @ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST", matches="true")
class CatalogImageSeedPostgresTest {
    @Autowired CatalogImageSeedService seed;
    @Autowired CatalogService catalog;
    @Autowired ShopService shop;
    @Autowired BackofficeManagementService management;
    @Autowired AuditTrailService audit;
    @Autowired EntityManager em;
    @Autowired CardCatalogRepository cards;
    @Autowired ElderCardRepository elders;
    @Autowired ConsumableCardRepository consumables;
    @Autowired CardPackRepository packs;
    @Autowired AuthService auth;
    @Autowired UserAccountRepository users;
    @Autowired RoleRepository roles;
    @Autowired org.springframework.transaction.PlatformTransactionManager tx;
    @TempDir Path dir;

    private byte[] png(int color) throws Exception {
        var image = new BufferedImage(24, 20, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, color);
        var out = new ByteArrayOutputStream(); assertTrue(ImageIO.write(image, "png", out)); image.flush();
        return out.toByteArray();
    }
    private String sha(byte[] bytes) { return new CatalogImageService.Payload(bytes, "image/png", null).sha256(); }
    private String row(String kind, String name, String file, byte[] bytes) throws Exception {
        Files.write(dir.resolve(file), bytes);
        return String.join("\t", kind, name, file, sha(bytes));
    }
    private FileSystemResource manifest(String... rows) throws Exception {
        Path path = dir.resolve("manifest.tsv");
        Files.writeString(path, String.join("\n", rows) + "\n");
        return new FileSystemResource(path);
    }
    private CardCatalog gustavo() { return cards.findByNameIgnoreCase("Gustavo").orElseThrow(); }
    private CardPack memories() { return packs.findByName("MEMORIES").orElseThrow(); }
    private int staff() {
        String key = "be85seed_" + UUID.randomUUID().toString().replace("-", "");
        var u = auth.register(key + "@example.org", key, "Test", "Staff", "LocalTest123!");
        u.setRoleId(roles.findByNameIgnoreCase("DEVELOPER").orElseThrow().getId());
        return users.saveAndFlush(u).getId();
    }
    private long marker(String kind, int id) {
        return em.createQuery("select count(p.id) from StaticPage p where p.slug=:slug", Long.class)
            .setParameter("slug", "ww-catalog-image-" + kind + "-" + id).getSingleResult();
    }
    private MockMultipartFile file(byte[] bytes) { return new MockMultipartFile("image", "synthetic.png", "image/png", bytes); }

    @Test void noManifestIsNoOp() {
        assertEquals(new CatalogImageSeedService.Result(0, 0), seed.importManifest(new FileSystemResource(dir.resolve("absent.tsv"))));
        assertEquals(0, marker("card", gustavo().getId()));
    }
    @Test void all65EldersAndFourPackModelsImportByNameAndSecondRunPreservesThem() throws Exception {
        var rows = new ArrayList<String>();
        var names = em.createQuery("select c.name from CardCatalog c where exists (select e.id from ElderCard e where e.cardId=c.id) order by c.name", String.class).getResultList();
        assertEquals(65, names.size());
        for (String name : names) rows.add(row("ELDER", name, "elder-" + rows.size() + ".png", png(0xff000000 | rows.size())));
        for (String code : List.of("MEMORIES", "MEDALS", "RELICS", "DRAWER")) rows.add(row("PACK", code, "pack-" + code.toLowerCase(Locale.ROOT) + ".png", png(0xff001100 | rows.size())));
        var source = manifest(rows.toArray(String[]::new));
        assertEquals(new CatalogImageSeedService.Result(69, 0), seed.importManifest(source));
        em.flush(); em.clear();
        var c = gustavo(); var p = memories();
        assertEquals("/api/images/cards/" + c.getId(), catalog.get(c.getId()).imageUrl());
        assertEquals("/api/images/packs/" + p.getId(), shop.packs().stream().filter(x -> x.id().equals(p.getId())).findFirst().orElseThrow().imageUrl());
        var updated = em.find(CardImage.class, c.getId()).getUpdatedAt();
        assertEquals(65, em.createQuery("select count(i) from CardImage i", Long.class).getSingleResult());
        assertEquals(4, em.createQuery("select count(i) from PackImage i", Long.class).getSingleResult());
        assertEquals(new CatalogImageSeedService.Result(0, 69), seed.importManifest(source));
        em.flush(); em.clear();
        assertEquals(updated, em.find(CardImage.class, c.getId()).getUpdatedAt());
    }
    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void exactBytesAndIndependentCommittedRuns() throws Exception {
        // Transaction-independent behavior: use a disposable synthetic pack, then remove it and its internal marker.
        int id = new TransactionTemplate(tx).execute(status -> {
            var p = new CardPack("BE85_SEED_" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT), null, 1, memories().getGameModeId());
            em.persist(p); em.flush(); return p.getId();
        });
        try {
            String name = packs.findById(id).orElseThrow().getName();
            var bytes = png(0xff123456); var source = manifest(row("PACK", name, "pack-test.png", bytes));
            assertEquals(new CatalogImageSeedService.Result(1, 0), seed.importManifest(source));
            var first = new TransactionTemplate(tx).execute(status -> em.find(PackImage.class, id));
            assertArrayEquals(bytes, first.getImageData());
            assertEquals(new CatalogImageSeedService.Result(0, 1), seed.importManifest(source));
            var second = new TransactionTemplate(tx).execute(status -> em.find(PackImage.class, id));
            assertEquals(first.getUpdatedAt(), second.getUpdatedAt());
        } finally {
            new TransactionTemplate(tx).executeWithoutResult(status -> {
                em.createQuery("delete from StaticPage p where p.slug=:slug").setParameter("slug", "ww-catalog-image-pack-" + id).executeUpdate();
                em.createQuery("delete from CardPack p where p.id=:id").setParameter("id", id).executeUpdate();
            });
        }
    }
    @Test void replacementByStaffIsNeverOverwritten() throws Exception {
        int id = gustavo().getId(); int subtype = elders.findByCardId(id).orElseThrow().getId();
        var source = manifest(row("ELDER", "Gustavo", "elder-test.png", png(0xff111111)));
        seed.importManifest(source); byte[] replacement = png(0xff222222);
        management.cardImage(staff(), "elder_cards", subtype, file(replacement));
        em.flush(); em.clear(); var updated = em.find(CardImage.class, id).getUpdatedAt();
        assertEquals(new CatalogImageSeedService.Result(0, 1), seed.importManifest(source));
        em.flush(); em.clear(); assertArrayEquals(replacement, em.find(CardImage.class, id).getImageData());
        assertEquals(updated, em.find(CardImage.class, id).getUpdatedAt());
    }
    @Test void staffDeletionAfterSeedIsNotRestored() throws Exception {
        int id = memories().getId(); var source = manifest(row("PACK", "MEMORIES", "pack-test.png", png(0xff333333)));
        seed.importManifest(source); management.deletePackImage(staff(), id); em.flush(); em.clear();
        assertEquals(new CatalogImageSeedService.Result(0, 1), seed.importManifest(source));
        assertNull(em.find(PackImage.class, id)); assertEquals(1, marker("pack", id));
    }
    @Test void deletionBeforeFirstSeedAlsoProtectsMissingModelImage() throws Exception {
        int id = gustavo().getId(); int subtype = elders.findByCardId(id).orElseThrow().getId();
        management.deleteCardImage(staff(), "elder_cards", subtype);
        var source = manifest(row("ELDER", "Gustavo", "elder-test.png", png(0xff444444)));
        assertEquals(new CatalogImageSeedService.Result(0, 1), seed.importManifest(source));
        assertNull(em.find(CardImage.class, id)); assertEquals(1, marker("card", id));
    }
    @Test void preexistingImageWithoutMarkerIsPreserved() throws Exception {
        int id = gustavo().getId(); byte[] original = png(0xff555555); em.persist(new CardImage(id, original, "image/png")); em.flush(); em.clear();
        var source = manifest(row("ELDER", "Gustavo", "elder-test.png", png(0xff666666)));
        assertEquals(new CatalogImageSeedService.Result(0, 1), seed.importManifest(source));
        assertArrayEquals(original, em.find(CardImage.class, id).getImageData()); assertEquals(1, marker("card", id));
    }
    @Test void priorGroupADeletionAuditProtectsModelWithoutMarker() throws Exception {
        int id = memories().getId(); audit.record(staff(), "DELETE", "pack_images", Integer.toString(id), Map.of("imageType", "image/png"), Map.of());
        var source = manifest(row("PACK", "MEMORIES", "pack-test.png", png(0xff777777)));
        assertEquals(new CatalogImageSeedService.Result(0, 1), seed.importManifest(source));
        assertNull(em.find(PackImage.class, id)); assertEquals(1, marker("pack", id));
    }
    @Test void checksumMismatchAndInvalidRasterAreRejected() throws Exception {
        int id = gustavo().getId(); var bytes = png(0xff888888);
        var source = manifest(row("ELDER", "Gustavo", "elder-test.png", bytes).replace(sha(bytes), "0".repeat(64)));
        assertThrows(IllegalStateException.class, () -> seed.importManifest(source));
        assertNull(em.find(CardImage.class, id)); assertEquals(0, marker("card", id));
        var invalid = manifest(row("ELDER", "Gustavo", "elder-test.png", new byte[]{1,2,3,4}));
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> seed.importManifest(invalid));
        assertNull(em.find(CardImage.class, id)); assertEquals(0, marker("card", id));
    }
    @Test void duplicateTargetsAndUnsafeFilenamesAreRejectedBeforeAnyWrite() throws Exception {
        var bytes = png(0xff999999); var one = row("ELDER", "Gustavo", "elder-test.png", bytes);
        assertThrows(IllegalStateException.class, () -> seed.importManifest(manifest(one, one)));
        assertThrows(IllegalStateException.class, () -> seed.importManifest(manifest(one.replace("elder-test.png", "../outside.png"))));
        assertNull(em.find(CardImage.class, gustavo().getId()));
    }
    @Test void cardKindMismatchAndMissingResourceAreRejected() throws Exception {
        var c = consumables.findAll().getFirst(); String name = cards.findById(c.getCardId()).orElseThrow().getName();
        var bytes = png(0xffaaaaaa);
        assertThrows(IllegalStateException.class, () -> seed.importManifest(manifest(row("ELDER", name, "elder-test.png", bytes))));
        var line = "ELDER\tGustavo\tmissing.png\t" + sha(bytes);
        assertThrows(IllegalStateException.class, () -> seed.importManifest(manifest(line)));
        assertNull(em.find(CardImage.class, gustavo().getId()));
    }
    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void failedBundleRollsBackAlreadyImportedEntry() throws Exception {
        int id = gustavo().getId(); var bytes = png(0xffbbbbbb);
        var source = manifest(row("ELDER", "Gustavo", "elder-test.png", bytes), row("ELDER", "ZZZ unknown model", "unknown.png", bytes));
        assertThrows(IllegalStateException.class, () -> seed.importManifest(source));
        new TransactionTemplate(tx).executeWithoutResult(status -> { assertNull(em.find(CardImage.class, id)); assertEquals(0, marker("card", id)); });
    }
}
