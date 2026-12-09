package com.wrinklewars.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.wrinklewars.entities.*;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.*;

/** Fixed player and public HTTP contracts. Persistence and game rules remain in the services. */
public final class PlayerApiContracts {
    private PlayerApiContracts() {}
    public record ProfileEditRequest(String name,String surname,String displayName,@Schema(description="Optional email, at most 254 characters",maxLength=254) String email) {}
    public record PasswordChangeRequest(String currentPassword,@Schema(description="At least 8 characters; at most 72 UTF-8 bytes") String newPassword) {}
    public record AccountDeleteRequest(String confirmation) {}
    public record StaffActivationRequest(String name,String surname,@Schema(maxLength=254) String email,String currentPassword,@Schema(description="At least 12 characters with uppercase, lowercase and digit; at most 72 UTF-8 bytes") String newPassword) {}
    public record CsrfResponse(String token) {}
    public record MessageResponse(String message) {}
    public record ProfileStats(long matches,long wins,long uniqueCards,long catalogSize) {}
    public record CreditsResponse(int credits,int rewardedMatchesToday,int maxRewardedMatches) {}
    public record StreakResponse(int streak) {}
    public record GameModeResponse(GameMode code,String name,boolean enabled) {}
    public record DeckRenameRequest(String name) {}
    public record ChallengeRequest(@Schema(type="integer",format="int32") Integer recipientId,@Schema(type="integer",format="int64") Long deckId,
        @Schema(allowableValues={"BASE","AILMENTS"},description="Omitted means BASE; AILMENTS is disabled") String mode) {
        @JsonCreator(mode=JsonCreator.Mode.PROPERTIES)
        public static ChallengeRequest read(@JsonProperty("recipientId") Object recipientId,@JsonProperty("deckId") Object deckId,@JsonProperty("mode") String mode) {
            return new ChallengeRequest(recipientId==null?null:Integer.valueOf(recipientId.toString()),parseId(deckId),mode);
        }
    }
    public record AutomaticChallengeRequest(@Schema(type="integer",format="int64") Long deckId,
        @Schema(allowableValues={"BASE","AILMENTS"},description="Omitted means BASE; AILMENTS is disabled") String mode) {
        @JsonCreator(mode=JsonCreator.Mode.PROPERTIES)
        public static AutomaticChallengeRequest read(@JsonProperty("deckId") Object deckId,@JsonProperty("mode") String mode) {return new AutomaticChallengeRequest(parseId(deckId),mode);}
    }
    public record ChallengeAcceptRequest(@Schema(type="integer",format="int64") Long deckId) {
        @JsonCreator(mode=JsonCreator.Mode.PROPERTIES)
        public static ChallengeAcceptRequest read(@JsonProperty("deckId") Object deckId) {return new ChallengeAcceptRequest(parseId(deckId));}
    }
    private static Long parseId(Object value) {return value==null?null:Long.valueOf(value.toString());}
    public record DeckValidationResponse(boolean valid,int weight,int maxWeight,int count,int maxFaction,List<String> errors) {
        public static DeckValidationResponse from(Map<String,Object> row) {
            return new DeckValidationResponse((Boolean)row.get("valid"),intValue(row,"weight"),intValue(row,"maxWeight"),
                intValue(row,"count"),intValue(row,"maxFaction"),list(row,"errors").stream().map(String.class::cast).toList());
        }
    }
    /** The existing dashboard trade summary has no physical copy references or JPA entities. */
    public record DashboardTrade(Long id,@Schema(nullable=true) Integer senderId,@Schema(nullable=true) Integer recipientId,
        @Schema(allowableValues={"PENDING","ACCEPTED","DECLINED","CANCELLED","EXPIRED"}) String status,
        @JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant expiresAt,@Schema(nullable=true) @JsonFormat(shape=JsonFormat.Shape.STRING) Instant acceptedAt,@Schema(nullable=true) @JsonFormat(shape=JsonFormat.Shape.STRING) Instant completedAt) {
        public static DashboardTrade from(TradeResponse t) {return new DashboardTrade(t.id(),t.senderId(),t.recipientId(),
            "COUNTER_OFFERED".equals(t.status())?"PENDING":t.status(),t.createdAt(),t.expiresAt(),t.acceptedAt(),t.completedAt());}
    }
    /** ISO dates refer to the Europe/Rome calendar, not UTC timestamps. */
    public record WeeklyAccessDay(@Schema(type="string",format="date") String date,
        @Schema(description="An access was recorded for this date; false means no observed access, not proof of historical absence") boolean accessed) {}
    public record WeeklyAccess(@Schema(type="string",format="date",description="Monday of the current Rome week") String weekStart,
        @Schema(type="string",format="date") String today,
        @Schema(description="Exactly seven days in Monday-to-Sunday order") List<WeeklyAccessDay> days) {}
    public record DashboardResponse(AuthResponse user,int streak,long unopenedPacks,
        @Schema(deprecated=true,description="Compatibility alias of latestBattles; replay is available only in the match detail") List<BattleSummary> matches,
        @Schema(deprecated=true,description="Legacy compact trade fields; use latestTrades") List<DashboardTrade> trades,int credits,int rewardedMatchesToday,
        @Schema(description="Highest recorded login streak; legacy accounts start from their known current streak") int bestStreak,
        @Schema(description="Positive DAILY_LOGIN and CHALLENGE_REWARD credits earned today in Europe/Rome") long dailyCredits,
        @Schema(description="Daily reward slot limit") int maxRewardedMatches,
        @Schema(description="At most five completed battles, newest completion first") List<BattleSummary> latestBattles,
        @Schema(description="At most five trade proposals, newest creation first") List<TradeResponse> latestTrades,
        @Schema(description="Observed access dates for the current Europe/Rome calendar week") WeeklyAccess weeklyAccess) {}
    /** Completed match detail; replay is typed and the legacy string remains available during client migration. */
    public record MatchResponse(Long id,Long seed,String opponentName,
        @Schema(allowableValues={"BASE","AILMENTS"}) String mode,@JsonProperty("isChallenger") boolean isChallenger,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,
        int playerHousePoints,int opponentHousePoints,int turns,@Schema(nullable=true) Integer winnerId,
        @Schema(allowableValues={"VITTORIA","PAREGGIO","SCONFITTA"}) String outcome,
        @Schema(allowableValues={"HOUSE_POINTS_ZERO","DECK_EXHAUSTED","TURN_LIMIT"}) String reason,
        @Schema(deprecated=true,description="Legacy persisted battle log JSON encoded as a string; use replay") String historyJson,
        @Schema(description="Structured persisted replay; turns are in canonical challenger/opponent orientation") BattleReplay replay) {
        public static MatchResponse from(Map<String,Object> row) {
            return new MatchResponse(((Number)row.get("id")).longValue(),longOrNull(row,"seed"),(String)row.get("opponentName"),(String)row.get("mode"),
                (Boolean)row.get("isChallenger"),(Instant)row.get("createdAt"),intValue(row,"playerHousePoints"),intValue(row,"opponentHousePoints"),
                intValue(row,"turns"),intOrNull(row,"winnerId"),(String)row.get("outcome"),(String)row.get("reason"),(String)row.get("historyJson"),(BattleReplay)row.get("replay"));
        }
    }
    /** Structured replay uses persisted metadata and canonical engine turns, never a new simulation. */
    public record BattleReplay(Long seed,String engineVersion,
        @JsonFormat(shape=JsonFormat.Shape.STRING) Instant startedAt,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant completedAt,
        List<BattleTurn> turns) {
        public static BattleReplay from(Long seed,String engineVersion,Instant startedAt,Instant completedAt,Map<?,?> row) {
            List<BattleTurn> turns=row.get("turns")==null?List.of():list(row,"turns").stream().map(x->BattleTurn.from((Map<?,?>)x)).toList();
            return new BattleReplay(seed,engineVersion,startedAt,completedAt,turns);
        }
    }
    // Older stored battle logs can omit fields. Do not invent values for them.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record BattleRound(String playerCard,String opponentCard,Integer playerId,Integer opponentId,Integer playerAttack,
        Integer opponentAttack,Integer playerHp,Integer opponentHp) {
        static BattleRound from(Map<?,?> row) {return new BattleRound((String)row.get("playerCard"),(String)row.get("opponentCard"),
            intOrNull(row,"playerId"),intOrNull(row,"opponentId"),intOrNull(row,"playerAttack"),intOrNull(row,"opponentAttack"),intOrNull(row,"playerHp"),intOrNull(row,"opponentHp"));}
    }
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record BattleTurn(Integer turn,List<BattleRound> rounds,Integer playerHousePoints,Integer opponentHousePoints,
        Integer damageToPlayerHouse,Integer damageToOpponentHouse) {
        static BattleTurn from(Map<?,?> row) {return new BattleTurn(intOrNull(row,"turn"),row.get("rounds")==null?null:list(row,"rounds").stream().map(x->BattleRound.from((Map<?,?>)x)).toList(),
            intOrNull(row,"playerHousePoints"),intOrNull(row,"opponentHousePoints"),intOrNull(row,"damageToPlayerHouse"),intOrNull(row,"damageToOpponentHouse"));}
    }
    /** No outcome, winner or reason fields are serialized while the battle is running. */
    @Schema(oneOf={RunningBattleProgress.class,CompletedBattleProgress.class},description="Only elapsed turns are visible; result fields exist only after completion")
    public sealed interface BattleProgress permits RunningBattleProgress,CompletedBattleProgress {
        static BattleProgress from(Map<String,Object> row) {
            long id=((Number)row.get("id")).longValue();String status=(String)row.get("status");
            Instant started=(Instant)row.get("startedAt"), finishes=(Instant)row.get("finishesAt");
            int visible=intValue(row,"visibleTurns"),total=intValue(row,"totalTurns"),myHouse=intValue(row,"myHouse"),otherHouse=intValue(row,"otherHouse");
            boolean challenger=(Boolean)row.get("isChallenger");
            List<BattleTurn> turns=list(row,"turns").stream().map(x->BattleTurn.from((Map<?,?>)x)).toList();
            if("COMPLETED".equals(status))return new CompletedBattleProgress(id,status,started,finishes,visible,total,turns,challenger,myHouse,otherHouse,
                (String)row.get("outcome"),intOrNull(row,"winnerId"),(String)row.get("reason"));
            return new RunningBattleProgress(id,status,started,finishes,visible,total,turns,challenger,myHouse,otherHouse);
        }
    }
    public record RunningBattleProgress(Long id,@Schema(allowableValues={"IN_PROGRESS"}) String status,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant startedAt,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant finishesAt,
        int visibleTurns,int totalTurns,List<BattleTurn> turns,@JsonProperty("isChallenger") boolean isChallenger,int myHouse,int otherHouse) implements BattleProgress {}
    public record CompletedBattleProgress(Long id,@Schema(allowableValues={"COMPLETED"}) String status,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant startedAt,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant finishesAt,
        int visibleTurns,int totalTurns,List<BattleTurn> turns,@JsonProperty("isChallenger") boolean isChallenger,int myHouse,int otherHouse,
        @Schema(allowableValues={"VITTORIA","PAREGGIO","SCONFITTA"}) String outcome,@Schema(nullable=true) Integer winnerId,
        @Schema(allowableValues={"HOUSE_POINTS_ZERO","DECK_EXHAUSTED","TURN_LIMIT"}) String reason) implements BattleProgress {}
    /** Non-boolean input must never be interpreted as affirmative cookie consent. */
    @JsonIgnoreProperties(ignoreUnknown=true)
    public record CookieRequest(@Schema(type="boolean",nullable=true) Boolean analytics,@Schema(type="boolean",nullable=true) Boolean marketing) {
        @JsonCreator(mode=JsonCreator.Mode.PROPERTIES)
        public static CookieRequest read(@JsonProperty("analytics") Object analytics,@JsonProperty("marketing") Object marketing) {
            return new CookieRequest(literalBoolean(analytics),literalBoolean(marketing));
        }
        private static Boolean literalBoolean(Object value) {
            if(value==null||value instanceof Boolean)return (Boolean)value;
            throw new IllegalArgumentException("Expected a JSON boolean");
        }
    }
    public record CookieResponse(boolean necessary,boolean analytics,boolean marketing,boolean recorded) {}
    public record ConsentResponse(Long id,boolean necessary,boolean analytics,boolean marketing,
        @Schema(allowableValues={"SALVATO","DECLINED"}) String action,String policyVersion,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant date) {}
    public record SupportRequest(@Schema(allowableValues={"CONTACT","SUPPORT"}) String type,String name,String email,String subject,String message) {}
    public record SupportReceipt(Long ticketId,@Schema(allowableValues={"OPENED","IN_PROGRESS","RESOLVED","CLOSED"}) String status,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt) {}
    public record SupportItem(Long id,@Schema(allowableValues={"CONTACT","SUPPORT"}) String type,String subject,String message,
        @Schema(allowableValues={"OPENED","IN_PROGRESS","RESOLVED","CLOSED"}) String status,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt) {}
    public record SupportReply(Long id,String text,@JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt,Integer authorId) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record MaintenanceResponse(boolean active,boolean scheduled,@Schema(nullable=true,description="Absent when no maintenance window exists") @JsonFormat(shape=JsonFormat.Shape.STRING) Instant startsAt,
        @Schema(nullable=true) @JsonFormat(shape=JsonFormat.Shape.STRING) Instant endsAt,@Schema(nullable=true) String message) {
        public static MaintenanceResponse from(Map<String,Object> row) {return new MaintenanceResponse((Boolean)row.get("active"),(Boolean)row.get("scheduled"),
            instantOrNull(row,"startsAt"),instantOrNull(row,"endsAt"),(String)row.get("message"));}
    }
    /** Maintains the strict administrative allowlist and delegates date validation to MaintenanceService. */
    public record MaintenanceScheduleRequest(@Schema(type="string",format="date-time",nullable=true) String startsAt,
        @Schema(type="string",format="date-time") String endsAt,String message) {
        @JsonCreator(mode=JsonCreator.Mode.PROPERTIES)
        public static MaintenanceScheduleRequest read(@JsonProperty("startsAt") Object startsAt,@JsonProperty("endsAt") Object endsAt,@JsonProperty("message") Object message) {
            return new MaintenanceScheduleRequest(literalText(startsAt),literalText(endsAt),literalText(message));
        }
        private static String literalText(Object value) {
            if(value==null||value instanceof String)return (String)value;
            throw new IllegalArgumentException("Expected a JSON string");
        }
        @JsonAnySetter public void unknown(String name,Object value) {throw new IllegalArgumentException("Unknown maintenance field");}
        public Map<String,Object> values() {Map<String,Object> row=new LinkedHashMap<>();row.put("startsAt",startsAt);row.put("endsAt",endsAt);row.put("message",message);return row;}
    }
    /** Public content with a preserved hierarchical group and a derived, one-based position. */
    public record PublicationResponse(Integer id,@Schema(allowableValues={"faq","annuncio"}) String kind,String title,String content,String group,
        @Schema(description="One-based position in this response, not a persisted rank",minimum="1") int order) {}
    private static int intValue(Map<?,?> row,String key) {return ((Number)row.get(key)).intValue();}
    private static Integer intOrNull(Map<?,?> row,String key) {return row.get(key)==null?null:intValue(row,key);}
    private static Long longOrNull(Map<?,?> row,String key) {return row.get(key)==null?null:((Number)row.get(key)).longValue();}
    private static Instant instantOrNull(Map<?,?> row,String key) {Object v=row.get(key);return v==null?null:v instanceof Instant i?i:Instant.parse(v.toString());}
    private static List<?> list(Map<?,?> row,String key) {return (List<?>)row.get(key);}
}
