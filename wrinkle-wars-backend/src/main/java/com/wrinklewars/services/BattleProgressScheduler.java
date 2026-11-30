package com.wrinklewars.services;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
@Component
public class BattleProgressScheduler {
    private final GameService gameService;
    public BattleProgressScheduler(GameService gameService){this.gameService=gameService;}
    @Scheduled(fixedDelay=500)
    public void finish(){gameService.completeDueBattles();}
}
