package com.wrinklewars.dto;

import com.wrinklewars.entities.Trade;
import java.time.Instant;

/**
 * The database retains a PENDING trade state until transfer completion.
 * An accepted trade card identifies a pending counteroffer.
 */
public record TradeResponse(Long id,Integer senderId,Integer recipientId,
    String status,Long offeredCardId,Integer requestedCardId,Instant expiresAt,Integer offeredModelId,
    Long counterOfferedCardId,Integer counterOfferedModelId,String senderName,String recipientName) {
    public TradeResponse withNames(String sender,String recipient) {
        return new TradeResponse(id,senderId,recipientId,status,offeredCardId,requestedCardId,expiresAt,offeredModelId,counterOfferedCardId,counterOfferedModelId,sender,recipient);
    }
    public static TradeResponse from(Trade s,Long offered,Integer requested,Integer offeredModelId,
                                       Long counterOffered,Integer counterOfferedModelId) {
        String status=switch(s.getStatus()) {
            case "PENDING" -> counterOffered==null?"PENDING":"COUNTER_OFFERED";
            case "ACCEPTED" -> "ACCEPTED";
            case "DECLINED" -> "DECLINED";
            case "CANCELLED" -> "CANCELLED";
            case "EXPIRED" -> "EXPIRED";
            default -> s.getStatus();
        };
        return new TradeResponse(s.getId(),s.getSenderId(),s.getRecipientId(),status,
            offered,requested,s.getExpiresAt(),offeredModelId,counterOffered,counterOfferedModelId,null,null);
    }
}
