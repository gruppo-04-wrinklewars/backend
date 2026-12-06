package com.wrinklewars.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.wrinklewars.entities.Notification;
import com.wrinklewars.entities.NotificationType;
import java.time.Instant;
import java.util.List;
import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonFormat;

/** Public notification contract; internal event keys and recipient IDs are omitted. */
public record NotificationResponse(Long id, NotificationType type, String title, String message,
    @JsonProperty("isRead") boolean isRead, @JsonFormat(shape=JsonFormat.Shape.STRING) Instant createdAt, @Schema(nullable=true) @JsonFormat(shape=JsonFormat.Shape.STRING) Instant readAt,
    @Schema(nullable=true) Integer actorId, @Schema(nullable=true) String actorName, @Schema(nullable=true) Long challengeId,
    @Schema(nullable=true) Long tradeId, @Schema(nullable=true) Integer publicationId) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(),n.getType(),n.getTitle(),n.getMessage(),n.isRead(),n.getCreatedAt(),n.getReadAt(),
            n.getActorId(),n.getActorName(),n.getChallengeId(),n.getTradeId(),n.getPublicationId());
    }
    public record InboxPage(List<NotificationResponse> items,int page,int size,long total,int totalPages) {}
    public record UnreadCount(long count) {}
    public record ReadAllResult(int updated) {}
}
