package com.wrinklewars.dto;

import com.wrinklewars.entities.Rarity;

import java.util.Map;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Carries the game rules exposed to clients.
 */
public record GameRules(
        int minDeckSize,
        int maxDeckSize,
        int baseWeight,
        int weightPerCard,
        int maxFactionNumerator,
        int maxFactionDenominator,
        int housePoints,
        int maxTurns,
        @Schema(description="Keys: PORCELAIN, SILVER, GOLD, DIAMOND; existing numeric limits, revised separately in BE-89") Map<Rarity, Integer> rarityLimits,
        @Schema(description="Keys: PORCELAIN, SILVER, GOLD, DIAMOND") Map<Rarity, Integer> copyLimits) {
}
