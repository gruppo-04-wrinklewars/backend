package com.wrinklewars.controllers;
import com.wrinklewars.security.*;
import com.wrinklewars.dto.*;
import com.wrinklewars.entities.*;
import com.wrinklewars.services.*;
import com.wrinklewars.repositories.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class GameController {
    private final CatalogService catalog;
    private final SessionIdentityService sessionIdentity;
    private final ChallengeRepository challenges;
    public GameController(CatalogService catalog,SessionIdentityService sessionIdentity,ChallengeRepository challenges) {
        this.catalog=catalog;this.sessionIdentity=sessionIdentity;this.challenges=challenges;
    }
    @GetMapping("/cards") public List<CardData> cards(){return catalog.all();}
    @GetMapping("/cards/{id}") public CardData card(@PathVariable Integer id){return catalog.get(id);}
    @GetMapping("/rules") public GameRules rules() {
        return new GameRules(15,20,90,5,1,2,20,40,
            Map.of(Rarity.PORCELAIN,30,Rarity.SILVER,8,Rarity.GOLD,4,Rarity.DIAMOND,2),
            Map.of(Rarity.PORCELAIN,4,Rarity.SILVER,3,Rarity.GOLD,2,Rarity.DIAMOND,1));
    }
    @GetMapping("/game-modes") public List<Map<String,Object>> modes() {
        return List.of(Map.of("code","BASE","name","Rissa","enabled",true),
            Map.of("code","AILMENTS","name","Acciacchi","enabled",false));
    }
}
