package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Defines elder card content for a pack.
 */
@org.hibernate.annotations.Check(constraints = "(quantity > 0)")
@Entity
@Table(name = "elder_pack_contents", uniqueConstraints = {@UniqueConstraint(name = "uq_contents_elders", columnNames = {"pack_id", "rarity_id"})}, indexes = {@Index(name = "idx_contents_elders_rarity", columnList = "rarity_id")})
public class ElderPackContents {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "pack_id", nullable = false)
    private Integer packId;
    @Column(name = "rarity_id", nullable = false)
    private Integer rarityId;
    @Column(nullable = false)
    private Short quantity;

    protected ElderPackContents() {}

    public ElderPackContents(Integer packId, Integer rarityId, short quantity) {
        this.packId = packId;
        this.rarityId = rarityId;
        this.quantity = quantity;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Integer getPackId() { return packId; }
    public void setPackId(Integer packId) { this.packId = packId; }
    public Integer getRarityId() { return rarityId; }
    public void setRarityId(Integer rarityId) { this.rarityId = rarityId; }
    public Short getQuantity() { return quantity; }
    public void setQuantity(Short quantity) { this.quantity = quantity; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pack_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_elder_pack_contents_pack_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private CardPack packReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rarity_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_elder_pack_contents_rarity_id"))
    private RarityCatalog rarityReference;

}
