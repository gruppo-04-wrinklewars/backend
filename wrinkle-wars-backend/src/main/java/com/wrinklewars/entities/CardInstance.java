package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Represents an individual owned copy of a catalog card.
 */
@org.hibernate.annotations.Check(constraints = "(version >= 0) AND (status IN ('AVAILABLE', 'LOCKED_TRADE', 'LOCKED_CHALLENGE'))")
@Entity
@Table(name = "card_instances", indexes = {@Index(name = "idx_instances_user_card", columnList = "user_id, card_id"), @Index(name = "idx_instances_user_status", columnList = "user_id, status")})
public class CardInstance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Integer userId;
    @Column(name = "card_id", nullable = false)
    private Integer cardId;
    /** Availability or reservation state used by trade and challenge services. */
    @Column(nullable = false, length = 24)
    private String status;
    /** Optimistic lock version, managed by the persistence provider. */
    @Version
    @Column(nullable = false)
    private Long version;
    @Column(nullable = false)
    private Instant acquiredAt;

    protected CardInstance() {}

    public CardInstance(Integer userId, Integer cardId) {
        this.userId = userId;
        this.cardId = cardId;
        this.status = "AVAILABLE";
        this.acquiredAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }
    public Integer getCardId() { return cardId; }
    public void setCardId(Integer cardId) { this.cardId = cardId; }
    public Long getVersion() { return version; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getAcquiredAt() { return acquiredAt; }
    public void setAcquiredAt(Instant acquiredAt) { this.acquiredAt = acquiredAt; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_card_instances_user_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private UserAccount userReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_card_instances_card_id"))
    private CardCatalog cardReference;

}
