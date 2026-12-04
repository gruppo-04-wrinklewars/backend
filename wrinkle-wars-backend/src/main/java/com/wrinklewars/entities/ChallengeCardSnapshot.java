package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Stores reserved card information associated with a challenge.
 */
@org.hibernate.annotations.Check(constraints = "(sequence > 0) AND (btrim(card_name_snapshot) <> '') AND ( (faction_snapshot_id IS NOT NULL AND rarity_snapshot_id IS NOT NULL AND atk_snapshot IS NOT NULL AND atk_snapshot > 0 AND hp_snapshot IS NOT NULL AND hp_snapshot > 0 AND consumable_category_snapshot_id IS NULL AND effect_code_snapshot IS NULL AND effect_text_snapshot IS NULL) OR (faction_snapshot_id IS NULL AND rarity_snapshot_id IS NULL AND atk_snapshot IS NULL AND hp_snapshot IS NULL AND consumable_category_snapshot_id IS NOT NULL AND effect_code_snapshot IS NOT NULL AND effect_text_snapshot IS NOT NULL) )")
@Entity
@Table(name = "challenge_card_snapshots", uniqueConstraints = {@UniqueConstraint(name = "uq_cards_challenge_instance", columnNames = {"challenge_id", "user_id", "card_instance_id"}), @UniqueConstraint(name = "uq_cards_challenge_sequence", columnNames = {"challenge_id", "user_id", "sequence"})}, indexes = {@Index(name = "idx_cards_challenge_user", columnList = "user_id"), @Index(name = "idx_cards_challenge_instance", columnList = "card_instance_id"), @Index(name = "idx_cards_challenge_catalog", columnList = "card_id, card_type_id"), @Index(name = "idx_cards_challenge_type", columnList = "card_type_id"), @Index(name = "idx_cards_challenge_faction", columnList = "faction_snapshot_id"), @Index(name = "idx_cards_challenge_rarity", columnList = "rarity_snapshot_id"), @Index(name = "idx_cards_challenge_category", columnList = "consumable_category_snapshot_id")})
public class ChallengeCardSnapshot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "challenge_id", nullable = false)
    private Long challengeId;
    @Column(name = "user_id", nullable = false)
    private Integer userId;
    @Column(name = "card_instance_id")
    private Long cardInstanceId;
    @Column(name = "card_id", nullable = false)
    private Integer cardId;
    @Column(name = "card_type_id", nullable = false)
    private Integer cardTypeId;
    @Column(nullable = false)
    private Short sequence;

    @Column(nullable = false, length = 100)
    private String cardNameSnapshot;
    @Column(name = "faction_snapshot_id")
    private Integer factionSnapshotId;
    @Column(name = "rarity_snapshot_id")
    private Integer raritySnapshotId;
    private Short atkSnapshot;
    private Short hpSnapshot;
    @Column(name = "consumable_category_snapshot_id")
    private Integer consumableCategorySnapshotId;

    @Column(length = 80)
    private String effectCodeSnapshot;

    @Column(columnDefinition = "text")
    private String effectTextSnapshot;

    public ChallengeCardSnapshot() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getChallengeId() { return challengeId; }
    public void setChallengeId(Long challengeId) { this.challengeId = challengeId; }
    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }
    public Long getCardInstanceId() { return cardInstanceId; }
    public void setCardInstanceId(Long cardInstanceId) { this.cardInstanceId = cardInstanceId; }
    public Integer getCardId() { return cardId; }
    public void setCardId(Integer cardId) { this.cardId = cardId; }
    public Integer getCardTypeId() { return cardTypeId; }
    public void setCardTypeId(Integer cardTypeId) { this.cardTypeId = cardTypeId; }
    public Short getSequence() { return sequence; }
    public void setSequence(Short sequence) { this.sequence = sequence; }
    public String getCardNameSnapshot() { return cardNameSnapshot; }
    public void setCardNameSnapshot(String cardNameSnapshot) { this.cardNameSnapshot = cardNameSnapshot; }
    public Integer getFactionSnapshotId() { return factionSnapshotId; }
    public void setFactionSnapshotId(Integer factionSnapshotId) { this.factionSnapshotId = factionSnapshotId; }
    public Integer getRaritySnapshotId() { return raritySnapshotId; }
    public void setRaritySnapshotId(Integer raritySnapshotId) { this.raritySnapshotId = raritySnapshotId; }
    public Short getAtkSnapshot() { return atkSnapshot; }
    public void setAtkSnapshot(Short atkSnapshot) { this.atkSnapshot = atkSnapshot; }
    public Short getHpSnapshot() { return hpSnapshot; }
    public void setHpSnapshot(Short hpSnapshot) { this.hpSnapshot = hpSnapshot; }
    public Integer getConsumableCategorySnapshotId() { return consumableCategorySnapshotId; }
    public void setConsumableCategorySnapshotId(Integer consumableCategorySnapshotId) { this.consumableCategorySnapshotId = consumableCategorySnapshotId; }
    public String getEffectCodeSnapshot() { return effectCodeSnapshot; }
    public void setEffectCodeSnapshot(String effectCodeSnapshot) { this.effectCodeSnapshot = effectCodeSnapshot; }
    public String getEffectTextSnapshot() { return effectTextSnapshot; }
    public void setEffectTextSnapshot(String effectTextSnapshot) { this.effectTextSnapshot = effectTextSnapshot; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "challenge_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenge_card_snapshots_challenge_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private Challenge challengeReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenge_card_snapshots_user_id"))
    private UserAccount userReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_instance_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenge_card_snapshots_card_instance_id"))
    private CardInstance cardInstanceReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenge_card_snapshots_card_id"))
    private CardCatalog cardReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_type_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenge_card_snapshots_card_type_id"))
    private CardType cardTypeReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "faction_snapshot_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenge_card_snapshots_faction_snapshot_id"))
    private FactionCatalog factionSnapshotReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rarity_snapshot_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenge_card_snapshots_rarity_snapshot_id"))
    private RarityCatalog raritySnapshotReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consumable_category_snapshot_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenge_card_snapshots_consumable_category_snapshot_id"))
    private ConsumableCategory consumableCategorySnapshotReference;

}
