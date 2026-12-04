package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;
import java.io.Serializable;

/**
 * Stores the advantage relationship between factions.
 */
@org.hibernate.annotations.Check(constraints = "(strong_faction_id <> weak_faction_id) AND (attack_bonus > 0)")
@Entity
@Table(name = "faction_advantages", uniqueConstraints = {@UniqueConstraint(name = "uq_advantages_strong", columnNames = {"strong_faction_id"}), @UniqueConstraint(name = "uq_advantages_weak", columnNames = {"weak_faction_id"})})
public class FactionAdvantage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "strong_faction_id", nullable = false)
    private Integer strongFactionId;
    @Column(name = "weak_faction_id", nullable = false)
    private Integer weakFactionId;
    @Column(nullable = false)
    private Short attackBonus;

    public FactionAdvantage() {}

    public Integer getId() { return id; }
    public Integer getStrongFactionId() { return strongFactionId; }
    public void setStrongFactionId(Integer strongFactionId) { this.strongFactionId = strongFactionId; }
    public Integer getWeakFactionId() { return weakFactionId; }
    public void setWeakFactionId(Integer weakFactionId) { this.weakFactionId = weakFactionId; }
    public Short getAttackBonus() { return attackBonus; }
    public void setAttackBonus(Short attackBonus) { this.attackBonus = attackBonus; }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "strong_faction_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_faction_advantages_strong_faction_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private FactionCatalog strongFactionReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "weak_faction_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_faction_advantages_weak_faction_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private FactionCatalog weakFactionReference;

}
