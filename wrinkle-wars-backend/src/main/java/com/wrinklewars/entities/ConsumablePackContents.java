package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Defines consumable card content for a pack.
 */
@org.hibernate.annotations.Check(constraints = "(quantity > 0)")
@Entity
@Table(name = "consumable_pack_contents", uniqueConstraints = {@UniqueConstraint(name = "uq_contents_consumables", columnNames = {"pack_id", "consumable_category_id"})}, indexes = {@Index(name = "idx_contents_consumables_category", columnList = "consumable_category_id")})
public class ConsumablePackContents {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "pack_id", nullable = false)
    private Integer packId;
    @Column(name = "consumable_category_id", nullable = false)
    private Integer consumableCategoryId;
    @Column(nullable = false)
    private Short quantity;

    public ConsumablePackContents() {}

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Integer getPackId() { return packId; }
    public void setPackId(Integer packId) { this.packId = packId; }
    public Integer getConsumableCategoryId() { return consumableCategoryId; }
    public void setConsumableCategoryId(Integer consumableCategoryId) { this.consumableCategoryId = consumableCategoryId; }
    public Short getQuantity() { return quantity; }
    public void setQuantity(Short quantity) { this.quantity = quantity; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pack_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_consumable_pack_contents_pack_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private CardPack packReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consumable_category_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_consumable_pack_contents_consumable_category_id"))
    private ConsumableCategory consumableCategoryReference;

}
