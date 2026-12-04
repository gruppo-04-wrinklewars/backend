package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Stores a public content record and optional publication and expiry times.
 */
@org.hibernate.annotations.Check(constraints = "(slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$') AND (btrim(title) <> '') AND (btrim(content) <> '')")
@Entity
@Table(name = "static_pages")
public class StaticPage {
    public StaticPage(String slug,String title,String content) {this.slug=slug;this.title=title;this.content=content;this.createdAt=Instant.now();this.updatedAt=this.createdAt;}
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 100, unique = true)
    private String slug;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(length = 255)
    private String metaDescription;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    /** Optional inclusive publication start; null means no lower bound. */
    private Instant publishAt;
    /** Optional exclusive expiry; null means no upper bound. */
    private Instant expireAt;
    public Instant getPublishAt(){return publishAt;}
    public void setPublishAt(Instant value){publishAt=value;}
    public Instant getExpireAt(){return expireAt;}
    public void setExpireAt(Instant value){expireAt=value;}

    protected StaticPage() {}

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getMetaDescription() { return metaDescription; }
    public void setMetaDescription(String metaDescription) { this.metaDescription = metaDescription; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
