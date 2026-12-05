package com.wrinklewars.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.wrinklewars.entities.Notification;
import com.wrinklewars.entities.NotificationType;
import java.time.Instant;
import java.util.List;

/** Public notification contract; internal event keys and recipient IDs are omitted. */
public record NotificationResponse(Long id, NotificationType type, String title, String message,
    @JsonProperty("isRead") boolean isRead, Instant createdAt, Instant readAt,
    Integer actorId, String actorName, Long challengeId, Long tradeId, Integer publicationId) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(),n.getType(),n.getTitle(),n.getMessage(),n.isRead(),n.getCreatedAt(),n.getReadAt(),
            n.getActorId(),n.getActorName(),n.getChallengeId(),n.getTradeId(),n.getPublicationId());
    }
    public record InboxPage(List<NotificationResponse> items,int page,int size,long total,int totalPages) {}
    public record UnreadCount(long count) {}
    public record ReadAllResult(int updated) {}
}
