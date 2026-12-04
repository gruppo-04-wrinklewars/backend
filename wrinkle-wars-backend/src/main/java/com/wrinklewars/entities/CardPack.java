package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Stores a pack definition, including availability and pricing.
 */
@org.hibernate.annotations.Check(constraints = "(btrim(name) <> '') AND (price_credits >= 0)")
@Entity
@Table(name = "card_packs", indexes = {@Index(name = "idx_packs_mode", columnList = "game_mode_id")})
public class CardPack {
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean active = true;
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    @Column(length = 100)
    private String displayName;
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    @Column(length = 500)
    private String imageUrl;
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 100, unique = true)
    private String name;

    @Column(columnDefinition = "text")
    private String description;
    @Column(nullable = false)
    private Integer priceCredits;
    @Column(name = "game_mode_id", nullable = false)
    private Integer gameModeId;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    protected CardPack() {}

    public CardPack(String name, String description, Integer priceCredits, Integer gameModeId) {
        this.name = name;
        this.description = description;
        this.priceCredits = priceCredits;
        this.gameModeId = gameModeId;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Integer getPriceCredits() { return priceCredits; }
    public void setPriceCredits(Integer priceCredits) { this.priceCredits = priceCredits; }
    public Integer getGameModeId() { return gameModeId; }
    public void setGameModeId(Integer gameModeId) { this.gameModeId = gameModeId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "game_mode_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_card_packs_game_mode_id"))
    private GameModeConfiguration gameModeReference;

}
