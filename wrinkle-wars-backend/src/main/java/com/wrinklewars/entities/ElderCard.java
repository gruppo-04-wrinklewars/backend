package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Stores catalog attributes specific to elder cards.
 */
@org.hibernate.annotations.Check(constraints = "(atk > 0) AND (hp > 0) AND (weight > 0)")
@Entity
@Table(name = "elder_cards", uniqueConstraints = {@UniqueConstraint(name = "uq_elders_card", columnNames = {"card_id"})}, indexes = {@Index(name = "idx_elders_faction", columnList = "faction_id"), @Index(name = "idx_elders_rarity", columnList = "rarity_id")})
public class ElderCard {
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean active = true;
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "card_id", nullable = false, unique = true)
    private Integer cardId;
    @Column(name = "faction_id", nullable = false)
    private Integer factionId;
    @Column(name = "rarity_id", nullable = false)
    private Integer rarityId;
    @Column(nullable = false)
    private Short atk;
    @Column(nullable = false)
    private Short hp;
    @Column(name = "weight", insertable = false, updatable = false, columnDefinition = "integer generated always as (atk + hp) stored")
    private Integer weight;

    protected ElderCard() {}

    public ElderCard(Integer cardId, Integer factionId, Integer rarityId, short atk, short hp) {
        this.cardId = cardId;
        this.factionId = factionId;
        this.rarityId = rarityId;
        this.atk = atk;
        this.hp = hp;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Integer getCardId() { return cardId; }
    public void setCardId(Integer cardId) { this.cardId = cardId; }
    public Integer getFactionId() { return factionId; }
    public void setFactionId(Integer factionId) { this.factionId = factionId; }
    public Integer getRarityId() { return rarityId; }
    public void setRarityId(Integer rarityId) { this.rarityId = rarityId; }
    public Integer getWeight() { return weight != null ? weight : atk + hp; }
    public Short getAtk() { return atk; }
    public void setAtk(Short atk) { this.atk = atk; }
    public Short getHp() { return hp; }
    public void setHp(Short hp) { this.hp = hp; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_elder_cards_card_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private CardCatalog cardReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "faction_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_elder_cards_faction_id"))
    private FactionCatalog factionReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rarity_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_elder_cards_rarity_id"))
    private RarityCatalog rarityReference;

}
