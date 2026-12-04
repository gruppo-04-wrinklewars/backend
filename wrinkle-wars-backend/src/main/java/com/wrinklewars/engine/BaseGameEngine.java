package com.wrinklewars.engine;

import java.util.*;

/** Pure, deterministic battle simulation: each turn ends after at least one creature is defeated. */
public final class BaseGameEngine {
    private BaseGameEngine() {}
    /** Immutable combat attributes copied from a card. */
    public record Fighter(int id,String name,String faction,int atk,int hp) {}
    /** Final simulation result; a null winner represents a draw. */
    public record Outcome(Integer winner,int houseA,int houseB,String reason,int turns,List<Map<String,Object>> history) {}
    private static class OnField {
        final Fighter card; int hp;
        OnField(Fighter c) {card=c;hp=c.hp();}
    }
    private static final Map<String,String> BEATS=Map.of(
        "WISE","GRUMBLERS", "GRUMBLERS","NOSTALGIC",
        "NOSTALGIC","FORGETFUL", "FORGETFUL","WISE");
    /**
     * Runs the battle simulation from the supplied inputs and returns the resulting battle record.
     *
     * @param cardsA ordered input deck of the challenger
     * @param cardsB ordered input deck of the opponent
     * @param seed deterministic shuffle seed
     * @return outcome with winner, remaining house points and turn history
     */
    public static Outcome play(List<Fighter> cardsA,List<Fighter> cardsB,long seed) {
        List<Fighter> a=new ArrayList<>(cardsA),b=new ArrayList<>(cardsB);
        // Shuffle defensive copies using separate deterministic random streams.
        Collections.shuffle(a,new Random(seed));
        Collections.shuffle(b,new Random(seed ^ 0x9E3779B97F4A7C15L));
        int ia=0,ib=0,houseA=20,houseB=20,turns=0;
        OnField left=a.isEmpty()?null:new OnField(a.get(ia++));
        OnField right=b.isEmpty()?null:new OnField(b.get(ib++));
        List<Map<String,Object>> logs=new ArrayList<>();
        while(left!=null&&right!=null&&houseA>0&&houseB>0&&turns<40) {
            turns++;
            List<Map<String,Object>> rounds=new ArrayList<>();
            int damageA=0,damageB=0;
            while(left.hp>0&&right.hp>0) {
                int beforeA=left.hp,beforeB=right.hp;
                int attackA=left.card.atk()+(right.card.faction().equals(BEATS.get(left.card.faction()))?1:0);
                int attackB=right.card.atk()+(left.card.faction().equals(BEATS.get(right.card.faction()))?1:0);
                // Both attacks resolve in the same round before either card is removed.
                left.hp-=attackB;right.hp-=attackA;
                boolean deathA=left.hp<=0,deathB=right.hp<=0;
                Map<String,Object> round=new LinkedHashMap<>();
                round.put("playerCard",left.card.name());round.put("opponentCard",right.card.name());
                round.put("playerId",left.card.id());round.put("opponentId",right.card.id());
                round.put("playerAttack",attackA);round.put("opponentAttack",attackB);
                round.put("playerHp",Math.max(0,left.hp));round.put("opponentHp",Math.max(0,right.hp));
                rounds.add(round);
                // Only a surviving card deals excess damage to the defeated side's house.
                if(deathA&&!deathB) damageA=Math.max(0,attackB-beforeA);
                if(deathB&&!deathA) damageB=Math.max(0,attackA-beforeB);
            }
            houseA=Math.max(0,houseA-damageA);
            houseB=Math.max(0,houseB-damageB);
            Map<String,Object> log=new LinkedHashMap<>();log.put("turn",turns);
            log.put("rounds",rounds);log.put("playerHousePoints",houseA);
            log.put("opponentHousePoints",houseB);
            log.put("damageToPlayerHouse",damageA);log.put("damageToOpponentHouse",damageB);
            logs.add(log);
            if(left.hp<=0)left=ia<a.size()?new OnField(a.get(ia++)):null;
            if(right.hp<=0)right=ib<b.size()?new OnField(b.get(ib++)):null;
        }
        String reason;
        Integer winner;
        // Resolve house depletion first, then deck exhaustion, then the turn limit.
        if(houseA==0||houseB==0) {
            reason="HOUSE_POINTS_ZERO";
            winner=houseA==houseB ? null : houseA>houseB ? 0 : 1;
        } else if(left==null||right==null) {
            reason="DECK_EXHAUSTED";
            if(left==null&&right==null) winner=houseA==houseB?null:houseA>houseB?0:1;
            else winner=left==null?1:0;
        } else {
            reason="TURN_LIMIT";
            winner=houseA==houseB?null:houseA>houseB?0:1;
        }
        return new Outcome(winner,houseA,houseB,reason,Math.max(1,turns),logs);
    }
}
