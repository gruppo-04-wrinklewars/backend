package com.wrinklewars.dto;

import com.wrinklewars.entities.GameMode;
import java.util.List;

public record DeckRequest(String name, List<Long> cardIds, GameMode mode) {
    public DeckRequest(String name, List<Long> cardIds) {
        this(name, cardIds, GameMode.BASE);
    }
}
