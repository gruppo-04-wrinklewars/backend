package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Stores historical ownership transfers of individual cards.
 */
@org.hibernate.annotations.Check(constraints = "(previous_owner_id <> new_owner_id)")
@Entity
@Table(name = "card_transfer_history", uniqueConstraints = {@UniqueConstraint(name = "uq_transfers_trade_instance", columnNames = {"trade_id", "card_instance_id"})}, indexes = {@Index(name = "idx_transfers_instance_date", columnList = "card_instance_id, transferred_at DESC"), @Index(name = "idx_transfers_previous", columnList = "previous_owner_id"), @Index(name = "idx_transfers_new", columnList = "new_owner_id")})
public class CardTransfer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "card_instance_id", nullable = false)
    private Long cardInstanceId;
    @Column(name = "trade_id", nullable = false)
    private Long tradeId;
    @Column(name = "previous_owner_id")
    private Integer previousOwnerId;
    @Column(name = "new_owner_id")
    private Integer newOwnerId;
    @Column(nullable = false)
    private Instant transferredAt;

    public CardTransfer() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getCardInstanceId() { return cardInstanceId; }
    public void setCardInstanceId(Long cardInstanceId) { this.cardInstanceId = cardInstanceId; }
    public Long getTradeId() { return tradeId; }
    public void setTradeId(Long tradeId) { this.tradeId = tradeId; }
    public Integer getPreviousOwnerId() { return previousOwnerId; }
    public void setPreviousOwnerId(Integer previousOwnerId) { this.previousOwnerId = previousOwnerId; }
    public Integer getNewOwnerId() { return newOwnerId; }
    public void setNewOwnerId(Integer newOwnerId) { this.newOwnerId = newOwnerId; }
    public Instant getTransferredAt() { return transferredAt; }
    public void setTransferredAt(Instant transferredAt) { this.transferredAt = transferredAt; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_instance_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_card_transfer_history_card_instance_id"))
    private CardInstance cardInstanceReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trade_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_card_transfer_history_trade_id"))
    private Trade tradeReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "previous_owner_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_card_transfer_history_previous_owner_id"))
    private UserAccount previousOwnerReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "new_owner_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_card_transfer_history_new_owner_id"))
    private UserAccount newOwnerReference;

}
