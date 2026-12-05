package com.wrinklewars;

import com.wrinklewars.engine.BaseGameEngine;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;


/** Checks deterministic combat, simultaneous defeat handling and deck-exhaustion outcomes without a database. */
class BaseGameEngineTest {
    private static BaseGameEngine.Fighter c(int id, String faction, int atk, int hp) {
        return new BaseGameEngine.Fighter(id, "Anziano " + id, faction, atk, hp);
    }
    @Test void sameSeedProducesSameBattle() {
        var a = List.of(c(1,"WISE",3,5),c(2,"NOSTALGIC",2,7));
        var b = List.of(c(3,"GRUMBLERS",3,5),c(4,"FORGETFUL",4,7));
        assertEquals(BaseGameEngine.play(a,b,1776L), BaseGameEngine.play(a,b,1776L));
    }
    @Test void simultaneousDeathsDealNoHouseDamage() {
        var a=List.of(c(1,"WISE",4,2));
        var b=List.of(c(2,"FORGETFUL",4,2));
        var result=BaseGameEngine.play(a,b,5L);
        assertNull(result.winner());
        assertEquals(20,result.houseA());
        assertEquals(20,result.houseB());
        assertEquals("DECK_EXHAUSTED",result.reason());
    }
    @Test void deckExhaustionDeterminesWinner() {
        var a=List.of(c(1,"WISE",4,10));
        var b=List.of(c(2,"GRUMBLERS",1,2));
        var result=BaseGameEngine.play(a,b,10L);
        assertEquals(0,result.winner());
        assertEquals(17,result.houseB());
    }
}
