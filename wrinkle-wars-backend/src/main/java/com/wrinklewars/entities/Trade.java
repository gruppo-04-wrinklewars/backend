package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Stores a trade request, participants and lifecycle state.
 */
@org.hibernate.annotations.Check(constraints = "(version >= 0) AND (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'CANCELLED')) AND (sender_id <> recipient_id) AND (expires_at > created_at) AND (accepted_at IS NULL OR accepted_at >= created_at) AND (completed_at IS NULL OR (accepted_at IS NOT NULL AND completed_at >= accepted_at)) AND (status <> 'ACCEPTED' OR (accepted_at IS NOT NULL AND completed_at IS NOT NULL))")
@Entity
@Table(name = "trades", indexes = {@Index(name = "idx_trades_sender_status", columnList = "sender_id, status"), @Index(name = "idx_trades_recipient_status", columnList = "recipient_id, status"), @Index(name = "idx_trades_status_expiration", columnList = "status, expires_at")})
public class Trade {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "sender_id")
    private Integer senderId;
    @Column(name = "recipient_id")
    private Integer recipientId;

    @Column(nullable = false, length = 24)
    private String status;
    @Version
    @Column(nullable = false)
    private Long version;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant expiresAt;
    private Instant acceptedAt;
    private Instant completedAt;

    protected Trade() {}

    public Trade(Integer senderId, Integer recipientId, Instant expiresAt) {
        this.senderId = senderId;
        this.recipientId = recipientId;
        this.status = "PENDING";
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Integer getSenderId() { return senderId; }
    public void setSenderId(Integer senderId) { this.senderId = senderId; }
    public Integer getRecipientId() { return recipientId; }
    public void setRecipientId(Integer recipientId) { this.recipientId = recipientId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getAcceptedAt() { return acceptedAt; }
    public void setAcceptedAt(Instant acceptedAt) { this.acceptedAt = acceptedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_trades_sender_id"))
    private UserAccount senderReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipient_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_trades_recipient_id"))
    private UserAccount recipientReference;

}
