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
        @com.fasterxml.jackson.annotation.JsonInclude(value=com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS,content=com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
        @Schema(description="Keys: PORCELAIN, SILVER, GOLD, DIAMOND; null value means no total rarity cap") Map<Rarity, Integer> rarityLimits,
        @Schema(description="Keys: PORCELAIN, SILVER, GOLD, DIAMOND") Map<Rarity, Integer> copyLimits,
        int maxDecks,int maxDeckNameLength,int maxRewardedMatches) {
}
