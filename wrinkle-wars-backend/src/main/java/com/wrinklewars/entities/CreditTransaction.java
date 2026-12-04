package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Records a credit movement in the account ledger.
 */
@org.hibernate.annotations.Check(constraints = "(amount <> 0) AND (opponent_id IS NULL OR opponent_id <> user_id) AND (num_nonnulls(challenge_id, purchase_id, trade_id) <= 1)")
@Entity
@Table(name = "credit_transactions", uniqueConstraints = {@UniqueConstraint(name = "uq_transactions_user_challenge", columnNames = {"user_id", "challenge_id"}), @UniqueConstraint(name = "uq_transactions_purchase", columnNames = {"purchase_id"})}, indexes = {@Index(name = "idx_transactions_user_date", columnList = "user_id, created_at DESC"), @Index(name = "idx_transactions_type", columnList = "transaction_type_id"), @Index(name = "idx_transactions_opponent", columnList = "opponent_id"), @Index(name = "idx_transactions_challenge", columnList = "challenge_id"), @Index(name = "idx_transactions_trade", columnList = "trade_id"), @Index(name = "idx_antifraud_daily", columnList = "user_id, transaction_type_id, created_at"), @Index(name = "idx_antifraud_opponent", columnList = "user_id, opponent_id, transaction_type_id, created_at")})
public class CreditTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Integer userId;
    @Column(name = "opponent_id")
    private Integer opponentId;
    @Column(name = "transaction_type_id", nullable = false)
    private Integer transactionTypeId;
    @Column(nullable = false)
    private Integer amount;
    @Column(name = "challenge_id")
    private Long challengeId;
    @Column(name = "purchase_id")
    private Long purchaseId;
    @Column(name = "trade_id")
    private Long tradeId;

    @Column(length = 255)
    private String description;
    @Column(nullable = false)
    private Instant createdAt;

    public CreditTransaction() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }
    public Integer getOpponentId() { return opponentId; }
    public void setOpponentId(Integer opponentId) { this.opponentId = opponentId; }
    public Integer getTransactionTypeId() { return transactionTypeId; }
    public void setTransactionTypeId(Integer transactionTypeId) { this.transactionTypeId = transactionTypeId; }
    public Integer getAmount() { return amount; }
    public void setAmount(Integer amount) { this.amount = amount; }
    public Long getChallengeId() { return challengeId; }
    public void setChallengeId(Long challengeId) { this.challengeId = challengeId; }
    public Long getPurchaseId() { return purchaseId; }
    public void setPurchaseId(Long purchaseId) { this.purchaseId = purchaseId; }
    public Long getTradeId() { return tradeId; }
    public void setTradeId(Long tradeId) { this.tradeId = tradeId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_credit_transactions_user_id"))
    private UserAccount userReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "opponent_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_credit_transactions_opponent_id"))
    private UserAccount opponentReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_type_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_credit_transactions_transaction_type_id"))
    private TransactionType transactionTypeReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "challenge_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_credit_transactions_challenge_id"))
    private Challenge challengeReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "purchase_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_credit_transactions_purchase_id"))
    private PackPurchase purchaseReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trade_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_credit_transactions_trade_id"))
    private Trade tradeReference;

}
