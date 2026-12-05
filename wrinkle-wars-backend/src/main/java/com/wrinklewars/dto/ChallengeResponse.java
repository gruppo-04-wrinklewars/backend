package com.wrinklewars.dto;
import com.wrinklewars.entities.Challenge;
import java.time.Instant;
/**
 * API representation of a challenge and its current status.
 */
public record ChallengeResponse(Long id,Integer challengerId,Integer challengedId,Long deckId,
    String mode,String status,Instant expiresAt,Instant completedAt,String challengerName,String opponentName,Instant createdAt,Instant acceptedAt) {
    public ChallengeResponse withNames(String challenger,String opponent) {
        return new ChallengeResponse(id,challengerId,challengedId,deckId,mode,status,expiresAt,completedAt,challenger,opponent,createdAt,acceptedAt);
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
