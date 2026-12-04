package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Stores the card quantities associated with a deck.
 */
@org.hibernate.annotations.Check(constraints = "(quantity > 0)")
@Entity
@Table(name = "deck_compositions", uniqueConstraints = {@UniqueConstraint(name = "uq_composition", columnNames = {"deck_id", "card_id"})}, indexes = {@Index(name = "idx_composition_card", columnList = "card_id")})
public class DeckComposition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "deck_id", nullable = false)
    private Long deckId;
    @Column(name = "card_id", nullable = false)
    private Integer cardId;
    @Column(nullable = false)
    private Short quantity;

    protected DeckComposition() {}

    public DeckComposition(Long deckId, Integer cardId, Short quantity) {
        this.deckId = deckId;
        this.cardId = cardId;
        this.quantity = quantity;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getDeckId() { return deckId; }
    public void setDeckId(Long deckId) { this.deckId = deckId; }
    public Integer getCardId() { return cardId; }
    public void setCardId(Integer cardId) { this.cardId = cardId; }
    public Short getQuantity() { return quantity; }
    public void setQuantity(Short quantity) { this.quantity = quantity; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deck_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_deck_compositions_deck_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private Deck deckReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_deck_compositions_card_id"))
    private CardCatalog cardReference;

}
