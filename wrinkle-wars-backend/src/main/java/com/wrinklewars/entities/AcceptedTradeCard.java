package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Persists the accepted card selection for a trade.
 */
@Entity
@Table(name = "accepted_trade_cards", uniqueConstraints = {@UniqueConstraint(name = "uq_accepted", columnNames = {"trade_id", "card_instance_id"})}, indexes = {@Index(name = "idx_accepted_instance", columnList = "card_instance_id")})
public class AcceptedTradeCard {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "trade_id", nullable = false)
    private Long tradeId;
    @Column(name = "card_instance_id", nullable = false)
    private Long cardInstanceId;

    public AcceptedTradeCard() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTradeId() { return tradeId; }
    public void setTradeId(Long tradeId) { this.tradeId = tradeId; }
    public Long getCardInstanceId() { return cardInstanceId; }
    public void setCardInstanceId(Long cardInstanceId) { this.cardInstanceId = cardInstanceId; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trade_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_accepted_trade_cards_trade_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private Trade tradeReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_instance_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_accepted_trade_cards_card_instance_id"))
    private CardInstance cardInstanceReference;

}
