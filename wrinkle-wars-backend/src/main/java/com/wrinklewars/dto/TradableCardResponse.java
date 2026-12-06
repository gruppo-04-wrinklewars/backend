package com.wrinklewars.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/** A model and its available quantity; a physical copy identifier is private to its owner. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TradableCardResponse(
    @Schema(description="Catalog card identifier", requiredMode=Schema.RequiredMode.REQUIRED) Integer cardId,
    @Schema(description="Exchangeable quantity, always positive", minimum="1", requiredMode=Schema.RequiredMode.REQUIRED) long quantity,
    @Schema(description="Eligible physical copy identifier, present only for the authenticated owner", requiredMode=Schema.RequiredMode.NOT_REQUIRED) Long instanceId) {}
