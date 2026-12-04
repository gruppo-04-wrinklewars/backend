package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Stores a challenge, its participants, status and match information.
 */
@org.hibernate.annotations.Check(constraints = "(version >= 0) AND (status IN ('PENDING', 'COMPLETED', 'DECLINED', 'EXPIRED', 'CANCELLED')) AND (end_reason IS NULL OR end_reason IN ('HOUSE_POINTS_ZERO', 'DECK_EXHAUSTED', 'TURN_LIMIT')) AND (challenger_id <> opponent_id) AND (winner_id IS NULL OR winner_id IN (challenger_id, opponent_id)) AND (expires_at > created_at) AND (accepted_at IS NULL OR accepted_at >= created_at) AND (completed_at IS NULL OR (accepted_at IS NOT NULL AND completed_at >= accepted_at)) AND (total_turns IS NULL OR total_turns BETWEEN 1 AND 40) AND (challenger_house_points IS NULL OR challenger_house_points BETWEEN 0 AND 20) AND (opponent_house_points IS NULL OR opponent_house_points BETWEEN 0 AND 20) AND (result_json IS NULL OR jsonb_typeof(result_json) = 'object') AND ( (status = 'COMPLETED'  AND seed IS NOT NULL AND engine_version IS NOT NULL AND result_json IS NOT NULL AND total_turns IS NOT NULL AND challenger_house_points IS NOT NULL AND opponent_house_points IS NOT NULL AND end_reason IS NOT NULL AND accepted_at IS NOT NULL AND completed_at IS NOT NULL) OR (status <> 'COMPLETED' AND result_json IS NULL AND end_reason IS NULL AND completed_at IS NULL AND winner_id IS NULL) )")
@Entity
@Table(name = "challenges", indexes = {@Index(name = "idx_challenges_challenger_status", columnList = "challenger_id, status"), @Index(name = "idx_challenges_opponent_status", columnList = "opponent_id, status"), @Index(name = "idx_challenges_audit_challenger", columnList = "challenger_id, completed_at DESC"), @Index(name = "idx_challenges_audit_opponent", columnList = "opponent_id, completed_at DESC"), @Index(name = "idx_challenges_status_expiration", columnList = "status, expires_at"), @Index(name = "idx_challenges_deck_challenger", columnList = "challenger_deck_id"), @Index(name = "idx_challenges_deck_opponent", columnList = "opponent_deck_id"), @Index(name = "idx_challenges_winner", columnList = "winner_id")})
public class Challenge {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "challenger_id")
    private Integer challengerId;
    @Column(name = "opponent_id")
    private Integer opponentId;
    @Column(name = "challenger_deck_id")
    private Long challengerDeckId;
    @Column(name = "opponent_deck_id")
    private Long opponentDeckId;
    @Column(name = "game_mode_id", nullable = false)
    private Integer gameModeId;

    @Column(nullable = false, length = 24)
    private String status;
    private Long seed;

    @Column(length = 30)
    private String engineVersion;
    @org.hibernate.annotations.ColumnTransformer(write = "?::jsonb")
    @Column(columnDefinition = "jsonb")
    private String resultJson;
    @Version
    @Column(nullable = false)
    private Long version;
    private Short totalTurns;
    private Short challengerHousePoints;
    private Short opponentHousePoints;

    @Column(length = 32)
    private String endReason;
    @Column(name = "winner_id")
    private Integer winnerId;
    // A deleted winner is distinct from a draw; no reference to the erased account remains.
    private Boolean deletedWinner;
    // Random, day-scoped grouping of erased opponents for the surviving player's daily slots.
    @Column(length=64) private String erasedOpponentSlotKey;
    public boolean isDeletedWinner() { return Boolean.TRUE.equals(deletedWinner); }
    public String getErasedOpponentSlotKey() { return erasedOpponentSlotKey; }
    public String opponentSlotKey(Integer viewer) {
        Integer opponent = viewer.equals(challengerId) ? opponentId : challengerId;
        return opponent != null ? "user:"+opponent : "erased:"+(erasedOpponentSlotKey == null ? id : erasedOpponentSlotKey);
    }
    public String outcomeFor(Integer viewer) {
        return winnerId == null && !isDeletedWinner() ? "PAREGGIO" : viewer.equals(winnerId) ? "VITTORIA" : "SCONFITTA";
    }
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant expiresAt;
    private Instant acceptedAt;
    private Instant completedAt;

    protected Challenge() {}

    public Challenge(Integer challengerId, Integer opponentId, Long challengerDeckId,
            Integer gameModeId, Instant expiresAt) {
        this.challengerId = challengerId;
        this.opponentId = opponentId;
        this.challengerDeckId = challengerDeckId;
        this.gameModeId = gameModeId;
        this.status = "PENDING";
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Integer getChallengerId() { return challengerId; }
    public void setChallengerId(Integer challengerId) { this.challengerId = challengerId; }
    public Integer getOpponentId() { return opponentId; }
    public void setOpponentId(Integer opponentId) { this.opponentId = opponentId; }
    public Long getChallengerDeckId() { return challengerDeckId; }
    public void setChallengerDeckId(Long challengerDeckId) { this.challengerDeckId = challengerDeckId; }
    public Long getOpponentDeckId() { return opponentDeckId; }
    public void setOpponentDeckId(Long opponentDeckId) { this.opponentDeckId = opponentDeckId; }
    public Integer getGameModeId() { return gameModeId; }
    public void setGameModeId(Integer gameModeId) { this.gameModeId = gameModeId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getSeed() { return seed; }
    public void setSeed(Long seed) { this.seed = seed; }
    public String getEngineVersion() { return engineVersion; }
    public void setEngineVersion(String engineVersion) { this.engineVersion = engineVersion; }
    public String getResultJson() { return resultJson; }
    public void setResultJson(String resultJson) { this.resultJson = resultJson; }
    public Short getTotalTurns() { return totalTurns; }
    public void setTotalTurns(Short totalTurns) { this.totalTurns = totalTurns; }
    public Short getChallengerHousePoints() { return challengerHousePoints; }
    public void setChallengerHousePoints(Short challengerHousePoints) { this.challengerHousePoints = challengerHousePoints; }
    public Short getOpponentHousePoints() { return opponentHousePoints; }
    public void setOpponentHousePoints(Short opponentHousePoints) { this.opponentHousePoints = opponentHousePoints; }
    public String getEndReason() { return endReason; }
    public void setEndReason(String endReason) { this.endReason = endReason; }
    public Integer getWinnerId() { return winnerId; }
    public void setWinnerId(Integer winnerId) { this.winnerId = winnerId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getAcceptedAt() { return acceptedAt; }
    public void setAcceptedAt(Instant acceptedAt) { this.acceptedAt = acceptedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "challenger_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenges_challenger_id"))
    private UserAccount challengerReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "opponent_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenges_opponent_id"))
    private UserAccount opponentReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "challenger_deck_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenges_challenger_deck_id"))
    private Deck challengerDeckReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "opponent_deck_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenges_opponent_deck_id"))
    private Deck opponentDeckReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "game_mode_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenges_game_mode_id"))
    private GameModeConfiguration gameModeReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "winner_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_challenges_winner_id"))
    private UserAccount winnerReference;

}
