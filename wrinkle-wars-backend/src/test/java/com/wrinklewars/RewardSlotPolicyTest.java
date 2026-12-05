package com.wrinklewars;

import com.wrinklewars.engine.RewardSlotPolicy;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Checks daily reward slots based on distinct opponents rather than repeated matches or results. */
class RewardSlotPolicyTest {
    @Test void repeatedOpponentConsumesOneSlot() {
        assertEquals(1,RewardSlotPolicy.usedSlots(List.of(10,10,10)));
        assertFalse(RewardSlotPolicy.eligible(List.of(10,10,10),10));
        assertTrue(RewardSlotPolicy.eligible(List.of(10,10,10),20));
    }
    @Test void threeDistinctOpponentsExhaustSlotsRegardlessOfResult() {
        assertEquals(3,RewardSlotPolicy.usedSlots(List.of(10,20,30)));
        assertFalse(RewardSlotPolicy.eligible(List.of(10,20,30),40));
        assertFalse(RewardSlotPolicy.eligible(List.of(10,20,30),20));
    }
    @Test void noPreviousMatchesAllowsFirstOpponent() {
        assertEquals(0,RewardSlotPolicy.usedSlots(List.of()));
        assertTrue(RewardSlotPolicy.eligible(List.of(),10));
    }
    @Test void twoDistinctOpponentsLeaveOneSlot() {
        assertEquals(2,RewardSlotPolicy.usedSlots(List.of(10,10,20,20)));
        assertTrue(RewardSlotPolicy.eligible(List.of(10,10,20,20),30));
    }
}
