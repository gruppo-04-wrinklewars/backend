package com.wrinklewars.dto;
import com.wrinklewars.entities.Challenge;
import java.time.Instant;
import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonFormat;
/**
 * API representation of a challenge and its current status.
 */
public record ChallengeResponse(Long id,@Schema(nullable=true) Integer challengerId,@Schema(nullable=true) Integer challengedId,@Schema(nullable=true) Long deckId,
    @Schema(allowableValues={"BASE","AILMENTS"}) String mode,
    @Schema(allowableValues={"PENDING","IN_PROGRESS","ACCEPTED","DECLINED","CANCELLED","EXPIRED"},description="ACCEPTED represents a completed challenge; IN_PROGRESS is virtual") String status,
    @JsonFormat(shape=JsonFormat.Shape.STRING) Instant expiresAt,@Schema(nullable=true) @JsonFormat(shape=JsonFormat.Shape.STRING) Instant completedAt,String challengerName,String opponentName,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,@Schema(nullable=true) @JsonFormat(shape=JsonFormat.Shape.STRING) Instant acceptedAt) {
    public ChallengeResponse withNames(String challenger,String opponent) {
        return new ChallengeResponse(id,challengerId,challengedId,deckId,mode,status,expiresAt,completedAt,challenger,opponent,createdAt,acceptedAt);
    }
    /** Missing and legacy-erased accounts never expose a participant identifier. */
    public ChallengeResponse withParticipants(com.wrinklewars.entities.UserAccount challenger,com.wrinklewars.entities.UserAccount opponent) {
        return new ChallengeResponse(id,challenger==null?null:challenger.getId(),opponent==null?null:opponent.getId(),
            challenger==null?null:deckId,mode,status,expiresAt,completedAt,challenger==null?"Account eliminato":challenger.historicalName(),
            opponent==null?"Account eliminato":opponent.historicalName(),createdAt,acceptedAt);
    }
    public static ChallengeResponse from(Challenge s,boolean running) {
        ChallengeResponse base=from(s);
        return running?new ChallengeResponse(base.id(),base.challengerId(),base.challengedId(),
            base.deckId(),base.mode(),"IN_PROGRESS",base.expiresAt(),base.completedAt(),null,null,base.createdAt(),base.acceptedAt()):base;
    }
    public static ChallengeResponse from(Challenge s) {
        return new ChallengeResponse(s.getId(),s.getChallengerId(),s.getOpponentId(),s.getChallengerDeckId(),
            "BASE",switch(s.getStatus()) {case "PENDING"->"PENDING";case "COMPLETED"->"ACCEPTED";
                case "DECLINED"->"DECLINED";case "CANCELLED"->"CANCELLED";
                case "EXPIRED"->"EXPIRED";default->s.getStatus();},
            s.getExpiresAt(),s.getCompletedAt(),null,null,s.getCreatedAt(),s.getAcceptedAt());
    }
}
