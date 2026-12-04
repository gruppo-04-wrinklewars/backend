package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Associates a pack purchase with a card obtained from it.
 */
@Entity
@Table(name = "pack_purchase_cards", uniqueConstraints = {@UniqueConstraint(name = "uq_purchases_cards_instance", columnNames = {"card_instance_id"})}, indexes = {@Index(name = "idx_purchases_cards_purchase", columnList = "purchase_id")})
public class PurchasedCard {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "purchase_id", nullable = false)
    private Long purchaseId;
    @Column(name = "card_instance_id", nullable = false)
    private Long cardInstanceId;

    protected PurchasedCard() {}

    public PurchasedCard(Long purchaseId, Long cardInstanceId) {
        this.purchaseId = purchaseId;
        this.cardInstanceId = cardInstanceId;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getPurchaseId() { return purchaseId; }
    public void setPurchaseId(Long purchaseId) { this.purchaseId = purchaseId; }
    public Long getCardInstanceId() { return cardInstanceId; }
    public void setCardInstanceId(Long cardInstanceId) { this.cardInstanceId = cardInstanceId; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_pack_purchase_cards_purchase_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private PackPurchase purchaseReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_instance_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_pack_purchase_cards_card_instance_id"))
    private CardInstance cardInstanceReference;

}
