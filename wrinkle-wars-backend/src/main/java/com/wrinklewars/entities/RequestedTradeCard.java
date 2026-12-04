package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Stores a card requested as part of a trade.
 */
@org.hibernate.annotations.Check(constraints = "(quantity > 0)")
@Entity
@Table(name = "requested_trade_cards", uniqueConstraints = {@UniqueConstraint(name = "uq_requested", columnNames = {"trade_id", "card_id"})}, indexes = {@Index(name = "idx_requested_card", columnList = "card_id")})
public class RequestedTradeCard {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "trade_id", nullable = false)
    private Long tradeId;
    @Column(name = "card_id", nullable = false)
    private Integer cardId;
    @Column(nullable = false)
    private Short quantity;

    protected RequestedTradeCard() {}

    public RequestedTradeCard(Long tradeId, Integer cardId, short quantity) {
        this.tradeId = tradeId;
        this.cardId = cardId;
        this.quantity = quantity;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTradeId() { return tradeId; }
    public void setTradeId(Long tradeId) { this.tradeId = tradeId; }
    public Integer getCardId() { return cardId; }
    public void setCardId(Integer cardId) { this.cardId = cardId; }
    public Short getQuantity() { return quantity; }
    public void setQuantity(Short quantity) { this.quantity = quantity; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trade_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_requested_trade_cards_trade_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private Trade tradeReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_requested_trade_cards_card_id"))
    private CardCatalog cardReference;

}
