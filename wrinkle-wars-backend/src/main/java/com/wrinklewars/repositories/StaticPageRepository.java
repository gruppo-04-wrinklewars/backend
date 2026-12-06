package com.wrinklewars.repositories;

import com.wrinklewars.entities.StaticPage;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for static page records, including the queries declared below.
 */
public interface StaticPageRepository extends JpaRepository<StaticPage, Integer> {
    /** Returns all FAQs and announcements whose publication window includes the supplied instant. */
    @org.springframework.data.jpa.repository.Query("select p from StaticPage p where p.slug like 'faq-%' or (p.slug like 'annuncio-%' and (p.publishAt is null or p.publishAt <= :now) and (p.expireAt is null or p.expireAt > :now))")
    java.util.List<StaticPage> publicAt(@org.springframework.data.repository.query.Param("now") java.time.Instant now);
    java.util.Optional<StaticPage> findBySlug(String slug);
    /** Locks a FAQ row while checking and updating its previous content. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from StaticPage p where p.slug = :slug")
    java.util.Optional<StaticPage> findBySlugForUpdate(@org.springframework.data.repository.query.Param("slug") String slug);
}
