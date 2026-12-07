package com.wrinklewars.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.wrinklewars.repositories.ChallengeRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Participant-relative completed battle without the persisted seed or replay log. */
public record BattleSummary(Long id,@Schema(allowableValues={"BASE","AILMENTS"}) String mode,
    @JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,@Schema(nullable=true) Integer opponentId,String opponentName,
    @Schema(allowableValues={"VITTORIA","PAREGGIO","SCONFITTA"}) String outcome,int playerHousePoints,int opponentHousePoints,int turns,
    @Schema(nullable=true) Integer winnerId,@Schema(allowableValues={"HOUSE_POINTS_ZERO","DECK_EXHAUSTED","TURN_LIMIT"}) String reason,
    @JsonProperty("isChallenger") boolean isChallenger) {
    public static BattleSummary from(ChallengeRepository.BattleRow r) {
        return new BattleSummary(r.getId(),r.getMode(),r.getCreatedAt(),r.getOpponentId(),r.getOpponentName(),r.getOutcome(),
            r.getPlayerHousePoints(),r.getOpponentHousePoints(),r.getTurns(),r.getWinnerId(),r.getReason(),r.getChallenger());
    }
}
