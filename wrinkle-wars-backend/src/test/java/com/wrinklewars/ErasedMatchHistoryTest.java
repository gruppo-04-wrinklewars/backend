package com.wrinklewars;

import com.wrinklewars.entities.Challenge;
import com.wrinklewars.engine.RewardSlotPolicy;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Checks surviving match results and daily reward slots after an opponent account is erased. */
class ErasedMatchHistoryTest {
    private Challenge match(Integer first,Integer second,Integer winner,boolean erasedWinner,String slotKey) throws Exception {
        Challenge c=new Challenge(first,second,null,1,Instant.now().plusSeconds(72*3600));
        c.setWinnerId(winner);
        for(var entry:java.util.Map.of("deletedWinner",erasedWinner,"erasedOpponentSlotKey",slotKey).entrySet()) {
            var field=Challenge.class.getDeclaredField(entry.getKey());field.setAccessible(true);field.set(c,entry.getValue());
        }
        return c;
    }
    @Test void deletedWinnerDoesNotBecomeDraw() throws Exception {
        assertEquals("SCONFITTA",match(10,null,null,true,"key1").outcomeFor(10));
        assertEquals("SCONFITTA",match(null,10,null,true,"key1").outcomeFor(10));
    }
    @Test void survivorWinAndDrawRemainUnchanged() throws Exception {
        assertEquals("VITTORIA",match(10,null,10,false,"key1").outcomeFor(10));
        assertEquals("PAREGGIO",match(null,10,null,false,"key1").outcomeFor(10));
    }
    @Test void erasedOpponentStillConsumesOneDailySlotWithoutAnAccountId() throws Exception {
        String key=match(10,null,null,true,"key1").opponentSlotKey(10);
        assertEquals(key,match(null,10,10,false,"key1").opponentSlotKey(10));
        assertEquals(1,RewardSlotPolicy.usedSlots(List.of(key,key)));
        assertFalse(RewardSlotPolicy.eligible(List.of(key),key));
        assertTrue(RewardSlotPolicy.eligible(List.of(key),"user:20"));
        assertFalse(RewardSlotPolicy.eligible(List.of(key,"user:20","user:30"),"user:40"));
    }
}
