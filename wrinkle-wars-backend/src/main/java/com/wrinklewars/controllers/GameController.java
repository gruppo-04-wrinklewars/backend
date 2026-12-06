package com.wrinklewars.controllers;
import static com.wrinklewars.dto.PlayerApiContracts.*;
import com.wrinklewars.security.*;
import com.wrinklewars.dto.*;
import com.wrinklewars.entities.*;
import com.wrinklewars.services.*;
import com.wrinklewars.repositories.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Exposes card catalog, game rules, deck management and match history endpoints.
 */
@RestController
@RequestMapping("/api")
public class GameController {
    private final GameService game;
    private final CatalogService catalog;
    private final SessionIdentityService sessionIdentity;
    private final ChallengeRepository challenges;
    public GameController(GameService game,CatalogService catalog,SessionIdentityService sessionIdentity,ChallengeRepository challenges) {
        this.game=game;this.catalog=catalog;this.sessionIdentity=sessionIdentity;this.challenges=challenges;
    }
    @GetMapping("/cards") public List<CardData> cards(){return catalog.all();}
    @GetMapping("/cards/{id}") public CardData card(@PathVariable Integer id){return catalog.get(id);}
    @GetMapping("/rules") public GameRules rules() {
        return new GameRules(15,20,90,5,1,2,20,40,
            Map.of(Rarity.PORCELAIN,30,Rarity.SILVER,8,Rarity.GOLD,4,Rarity.DIAMOND,2),
            Map.of(Rarity.PORCELAIN,4,Rarity.SILVER,3,Rarity.GOLD,2,Rarity.DIAMOND,1));
    }
    @GetMapping("/game-modes") public List<GameModeResponse> modes() {
        return List.of(new GameModeResponse(GameMode.BASE,"Rissa",true),
            new GameModeResponse(GameMode.AILMENTS,"Acciacchi",false));
    }
    @PostMapping("/decks/validate") public DeckValidationResponse validate(@RequestBody DeckRequest req,HttpServletRequest request) {
        return DeckValidationResponse.from(game.validate(sessionIdentity.require(request).getId(),req.cardIds()));
    }
    @GetMapping({"/decks","/my-decks"}) public List<DeckSummary> decks(HttpServletRequest request) {return game.list(sessionIdentity.require(request).getId());}
    @GetMapping("/decks/{id}") public DeckSummary deck(@PathVariable Long id,HttpServletRequest request) {return game.detail(sessionIdentity.require(request).getId(),id);}
    @PostMapping("/decks") @ResponseStatus(HttpStatus.CREATED)
    public DeckSummary create(@RequestBody DeckRequest req,HttpServletRequest request) {
        return game.save(sessionIdentity.require(request).getId(),null,req);
    }
    @PutMapping("/decks/{id}") public DeckSummary update(@PathVariable Long id,@RequestBody DeckRequest req,HttpServletRequest request) {
        return game.save(sessionIdentity.require(request).getId(),id,req);
    }
    @PatchMapping("/decks/{id}") public DeckSummary rename(@PathVariable Long id,@RequestBody DeckRenameRequest req,HttpServletRequest request) {
        return game.rename(sessionIdentity.require(request).getId(),id,req.name());
    }
    @DeleteMapping("/decks/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id,HttpServletRequest request){game.delete(sessionIdentity.require(request).getId(),id);}
    @GetMapping({"/matches","/battles/history"}) public List<MatchResponse> matches(HttpServletRequest request) {
        return game.matches(sessionIdentity.require(request).getId()).stream().map(MatchResponse::from).toList();
    }
    @GetMapping("/matches/{id}") public MatchResponse match(@PathVariable Long id,HttpServletRequest request) {
        return MatchResponse.from(game.match(sessionIdentity.require(request).getId(),challenges.findById(id).orElseThrow(()->new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND,"Partita non trovata"))));
    }
}
