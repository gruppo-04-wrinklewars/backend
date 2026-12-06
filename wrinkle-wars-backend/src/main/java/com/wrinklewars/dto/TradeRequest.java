package com.wrinklewars.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import io.swagger.v3.oas.annotations.media.Schema;

/** Complete one-for-one proposal. A requested model never identifies a third party's physical copy. */
public record TradeRequest(
    @NotNull @Positive @Schema(description="Recipient player identifier") Integer recipientId,
    @NotNull @Positive @Schema(description="Physical card instance owned by the sender") Long offeredCardId,
    @NotNull @Positive @Schema(description="Catalog card model requested from the recipient") Integer requestedCardId) {}
