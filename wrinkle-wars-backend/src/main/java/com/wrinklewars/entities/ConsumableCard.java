package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Stores catalog attributes specific to consumable cards.
 */
@org.hibernate.annotations.Check(constraints = "(btrim(effect_code) <> '') AND (btrim(effect_text) <> '')")
@Entity
@Table(name = "consumable_cards", uniqueConstraints = {@UniqueConstraint(name = "uq_consumables_card", columnNames = {"card_id"}), @UniqueConstraint(name = "uq_consumables_code", columnNames = {"effect_code"})}, indexes = {@Index(name = "idx_consumables_category", columnList = "consumable_category_id")})
public class ConsumableCard {
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean active = true;
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(name = "card_id", nullable = false, unique = true)
    private Integer cardId;
    @Column(name = "consumable_category_id", nullable = false)
    private Integer consumableCategoryId;

    @Column(nullable = false, length = 80, unique = true)
    private String effectCode;

    @Column(nullable = false, columnDefinition = "text")
    private String effectText;

    public ConsumableCard() {}

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Integer getCardId() { return cardId; }
    public void setCardId(Integer cardId) { this.cardId = cardId; }
    public Integer getConsumableCategoryId() { return consumableCategoryId; }
    public void setConsumableCategoryId(Integer consumableCategoryId) { this.consumableCategoryId = consumableCategoryId; }
    public String getEffectCode() { return effectCode; }
    public void setEffectCode(String effectCode) { this.effectCode = effectCode; }
    public String getEffectText() { return effectText; }
    public void setEffectText(String effectText) { this.effectText = effectText; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_consumable_cards_card_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private CardCatalog cardReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consumable_category_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_consumable_cards_consumable_category_id"))
    private ConsumableCategory consumableCategoryReference;

}
