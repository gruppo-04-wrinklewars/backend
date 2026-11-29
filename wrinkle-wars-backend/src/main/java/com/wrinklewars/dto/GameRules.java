package com.wrinklewars.dto;

import com.wrinklewars.entities.Rarity;

import java.util.Map;

public record GameRules(
        int minDeckSize,
        int maxDeckSize,
        int baseWeight,
        int weightPerCard,
        int maxFactionNumerator,
        int maxFactionDenominator,
        int housePoints,
        int maxTurns,
        Map<Rarity, Integer> rarityLimits,
        Map<Rarity, Integer> copyLimits) {
}
