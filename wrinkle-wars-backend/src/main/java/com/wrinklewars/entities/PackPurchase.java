package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Records a pack assigned to or purchased by an account.
 */
@org.hibernate.annotations.Check(constraints = "(credits_spent >= 0)")
@Entity
@Table(name = "pack_purchases", indexes = {@Index(name = "idx_purchases_user_date", columnList = "user_id, purchased_at DESC"), @Index(name = "idx_purchases_pack", columnList = "pack_id")})
public class PackPurchase {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Integer userId;
    @Column(name = "pack_id", nullable = false)
    private Integer packId;
    @Column(nullable = false)
    private Integer creditsSpent;
    @Column(nullable = false)
    private Instant purchasedAt;
    @Column(nullable = false, length = 20)
    private String status = "UNOPENED";
    private Instant openedAt;

    protected PackPurchase() {}

    public PackPurchase(Integer userId, Integer packId, Integer creditsSpent) {
        this.userId = userId;
        this.packId = packId;
        this.creditsSpent = creditsSpent;
        this.purchasedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }
    public Integer getPackId() { return packId; }
    public void setPackId(Integer packId) { this.packId = packId; }
    public Integer getCreditsSpent() { return creditsSpent; }
    public void setCreditsSpent(Integer creditsSpent) { this.creditsSpent = creditsSpent; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getOpenedAt() { return openedAt; }
    public void setOpenedAt(Instant openedAt) { this.openedAt = openedAt; }
    public Instant getPurchasedAt() { return purchasedAt; }
    public void setPurchasedAt(Instant purchasedAt) { this.purchasedAt = purchasedAt; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_pack_purchases_user_id"))
    private UserAccount userReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pack_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_pack_purchases_pack_id"))
    private CardPack packReference;

}
