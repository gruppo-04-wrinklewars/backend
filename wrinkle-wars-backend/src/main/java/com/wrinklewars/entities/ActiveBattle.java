package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;

/** Deterministic battle result calculated in advance and revealed over time. */
@Entity
@Table(name="active_battles", indexes=@Index(name="idx_battles_expiration", columnList="expected_end_at"))
public class ActiveBattle {
    @Id @Column(name="challenge_id") private Long challengeId;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="challenge_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name = "fk_active_battles_challenge_id"))
    private Challenge challenge;
    @Column(nullable=false) private Instant startedAt;
    @Column(nullable=false) private Instant expectedEndAt;
    @Column(nullable=false) private Long seed;
    @Column(nullable=false) private Integer totalTurns;
    @Column(nullable=false) private Integer challengerHousePoints;
    @Column(nullable=false) private Integer opponentHousePoints;
    @Column(length=32,nullable=false) private String endReason;
    private Integer winnerId;
    @org.hibernate.annotations.ColumnTransformer(write="?::jsonb")
    @Column(columnDefinition="jsonb",nullable=false)
    private String outcomeJson;
    protected ActiveBattle() {}
    public ActiveBattle(Long challengeId,Instant start,int turns,long seed,int houseA,int houseB,String reason,Integer winner,String data) {
        this.challengeId=challengeId;this.startedAt=start;
        this.expectedEndAt=start.plusMillis(turns*500L);this.totalTurns=turns;this.seed=seed;
        this.challengerHousePoints=houseA;this.opponentHousePoints=houseB;
        this.endReason=reason;this.winnerId=winner;this.outcomeJson=data;
    }
    public Long getChallengeId(){return challengeId;}
    public Instant getStartedAt(){return startedAt;}
    public Instant getExpectedEndAt(){return expectedEndAt;}
    public Long getSeed(){return seed;}
    public Integer getTotalTurns(){return totalTurns;}
    public Integer getChallengerHousePoints(){return challengerHousePoints;}
    public Integer getOpponentHousePoints(){return opponentHousePoints;}
    public String getEndReason(){return endReason;}
    public Integer getWinnerId(){return winnerId;}
    public String getOutcomeJson(){return outcomeJson;}
}
