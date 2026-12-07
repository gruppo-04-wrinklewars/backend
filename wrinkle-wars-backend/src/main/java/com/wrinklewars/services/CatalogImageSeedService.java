package com.wrinklewars.services;

import com.wrinklewars.entities.*;
import jakarta.persistence.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Imports only reviewed, packaged artwork; never accesses a network or overwrites a staff image. */
@Service
public class CatalogImageSeedService {
    private static final String PREFIX = "ww-catalog-image-";
    private static final int MAX_ENTRIES = 84;
    private final EntityManager em;
    public CatalogImageSeedService(EntityManager em) { this.em = em; }
    public record Result(int imported, int preserved) {}
    private record Entry(String kind, String name, String file, String sha256) {
        boolean pack() { return "PACK".equals(kind); }
        String type() {
            if (file.endsWith(".png")) return "image/png";
            if (file.endsWith(".webp")) return "image/webp";
            return "image/jpeg";
        }
    }
    private static IllegalStateException invalid(String message) {
        return new IllegalStateException("Catalog artwork: " + message);
    }
    private static String marker(String namespace, int id) { return PREFIX + namespace + "-" + id; }
    private static boolean marked(EntityManager em, String namespace, int id) {
        return em.createQuery("select count(p.id) from StaticPage p where p.slug=:slug", Long.class)
            .setParameter("slug", marker(namespace, id)).getSingleResult() > 0;
    }
    /** Must be called under the model write lock, in the same transaction as the image change. */
    static void protect(EntityManager em, String namespace, int id) {
        if (!marked(em, namespace, id)) {
            em.persist(new StaticPage(marker(namespace, id), "Catalog artwork import protection", "Processed or managed by staff"));
        }
    }
    private boolean previouslyManaged(String table, int id) {
        // Group A may have audited an upload/deletion before protection markers existed.
        return em.createQuery("select count(a.id) from BackofficeAuditLog a where a.tableName=:table and a.recordId=:id", Long.class)
            .setParameter("table", table).setParameter("id", Integer.toString(id)).getSingleResult() > 0;
    }
    private static List<Entry> parse(Resource manifest) throws IOException {
        // A manifest is tiny; cap its size even if it is mistakenly generated from a binary file.
        byte[] raw;
        try (InputStream in = manifest.getInputStream()) { raw = in.readNBytes(65537); }
        if (raw.length > 65536) throw invalid("manifest too large");
        List<Entry> entries = new ArrayList<>();
        Set<String> targets = new HashSet<>(), files = new HashSet<>();
        for (String line : new String(raw, StandardCharsets.UTF_8).split("\\R")) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] c = line.split("\\t", -1);
            if (c.length != 4 || !Set.of("ELDER", "CONSUMABLE", "PACK").contains(c[0]) || c[1].isBlank() || c[1].length() > 100
                || !c[2].matches("[a-z0-9][a-z0-9-]{0,80}\\.(png|jpe?g|webp)") || !c[3].matches("[0-9a-f]{64}")) {
                throw invalid("malformed manifest row");
            }
            String namespace = c[0].equals("PACK") ? "pack" : "card";
            if (!targets.add(namespace + ":" + c[1]) || !files.add(c[2])) throw invalid("duplicate model or filename");
            entries.add(new Entry(c[0], c[1], c[2], c[3]));
            if (entries.size() > MAX_ENTRIES) throw invalid("too many entries");
        }
        // Deterministic lock order even if two processes use differently ordered manifests.
        entries.sort(Comparator.comparing(Entry::pack).thenComparing(Entry::name));
        return entries;
    }
    private int lockModel(Entry entry) {
        if (entry.pack()) {
            var models = em.createQuery("select p from CardPack p where p.name=:name", CardPack.class)
                .setParameter("name", entry.name()).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
            if (models.size() != 1) throw invalid("missing or ambiguous pack: " + entry.name());
            return models.getFirst().getId();
        }
        var models = em.createQuery("select c from CardCatalog c where c.name=:name", CardCatalog.class)
            .setParameter("name", entry.name()).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        if (models.size() != 1) throw invalid("missing or ambiguous card: " + entry.name());
        int id = models.getFirst().getId();
        String entity = entry.kind().equals("ELDER") ? "ElderCard" : "ConsumableCard";
        if (em.createQuery("select count(c.id) from " + entity + " c where c.cardId=:id", Long.class)
            .setParameter("id", id).getSingleResult() != 1) throw invalid("wrong card kind: " + entry.name());
        return id;
    }
    private CatalogImageValidator.Validated read(Resource manifest, Entry entry) throws IOException {
        byte[] bytes;
        try (InputStream in = manifest.createRelative(entry.file()).getInputStream()) {
            bytes = in.readNBytes((int) CatalogImageValidator.MAX_BYTES + 1);
        }
        CatalogImageValidator.checkSize(bytes.length);
        String actual = new CatalogImageService.Payload(bytes, entry.type(), null).sha256();
        if (!actual.equals(entry.sha256())) throw invalid("SHA-256 mismatch: " + entry.file());
        return CatalogImageValidator.validate(bytes, entry.type());
    }
    /** A missing manifest is a no-op. A present manifest is processed atomically, after catalog initialization. */
    @Transactional
    public Result importManifest(Resource manifest) {
        if (!manifest.exists()) return new Result(0, 0);
        int imported = 0, preserved = 0;
        try {
            for (Entry entry : parse(manifest)) {
                int id = lockModel(entry);
                String namespace = entry.pack() ? "pack" : "card";
                if (marked(em, namespace, id)) { preserved++; continue; }
                boolean existing = (entry.pack() ? CatalogImageService.packUrl(em, id) : CatalogImageService.cardUrl(em, id)) != null;
                if (existing || previouslyManaged(entry.pack() ? "pack_images" : "card_images", id)) {
                    protect(em, namespace, id); preserved++; continue;
                }
                var valid = read(manifest, entry);
                Object image = entry.pack() ? new PackImage(id, valid.data(), valid.type()) : new CardImage(id, valid.data(), valid.type());
                em.persist(image);
                protect(em, namespace, id);
                // Release the binary entity and its dirty-check snapshot after each flush, not after the whole bundle.
                em.flush(); em.detach(image);
                imported++;
            }
            return new Result(imported, preserved);
        } catch (IOException ex) { throw new IllegalStateException("Cannot read catalog artwork bundle", ex); }
    }
}
