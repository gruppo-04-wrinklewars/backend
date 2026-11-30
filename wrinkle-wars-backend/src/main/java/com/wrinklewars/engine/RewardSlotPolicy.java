package com.wrinklewars.engine;

import java.util.*;

/** A daily slot is consumed by the first completed match against each distinct opponent. */
public final class RewardSlotPolicy {
    public static final int DAILY_LIMIT = 3;
    private RewardSlotPolicy() {}
    public static <T> int usedSlots(Collection<T> previousOpponents) {
        return Math.min(DAILY_LIMIT, new HashSet<>(previousOpponents).size());
    }
    public static <T> boolean eligible(Collection<T> previousOpponents, T opponent) {
        return !previousOpponents.contains(opponent) && usedSlots(previousOpponents) < DAILY_LIMIT;
    }
}
