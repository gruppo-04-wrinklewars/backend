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
    @GetMapping("/cards") public List<CardData> cards(@RequestParam(defaultValue="false") boolean activeOnly){return catalog.all().stream().filter(c->!activeOnly||c.active()).toList();}
    @GetMapping("/cards/{id}") public CardData card(@PathVariable Integer id){return catalog.get(id);}
    @GetMapping("/rules") public GameRules rules() {
        return game.rules();
    }
    /** Lists the stable public mode codes independently of maintenance status. */
    @io.swagger.v3.oas.annotations.Operation(summary="List game modes",description="Public. BASE (Rissa) is enabled; AILMENTS (Acciacchi) is disabled. Deck validation/save and direct/automatic challenges reject AILMENTS with HTTP 409; maintenance is a separate restriction.")
    @GetMapping("/game-modes") public List<GameModeResponse> modes() {
        return List.of(new GameModeResponse(GameMode.BASE,"Rissa",true),
            new GameModeResponse(GameMode.AILMENTS,"Acciacchi",false));
    }
    @PostMapping("/decks/validate") public DeckValidationResponse validate(@RequestBody DeckRequest req,HttpServletRequest request) {
        return DeckValidationResponse.from(game.validate(sessionIdentity.require(request).getId(),req.cardIds(),req.mode()));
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
    @io.swagger.v3.oas.annotations.Operation(summary="Completed battle summaries",description="Participant only. Page is zero-based; limit defaults to 20 (1–100). Ordered by completedAt DESC, id DESC. Replay only at GET /api/matches/{id}.")
    @GetMapping({"/matches","/battles/history"}) public List<BattleSummary> matches(
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int limit,HttpServletRequest request) {
        return game.history(sessionIdentity.require(request).getId(),page,limit);
    }
    /** Returns the stored replay only to a participant after settlement. */
    @io.swagger.v3.oas.annotations.Operation(summary="Completed match replay",description="Participant only. Missing match: 404; another player: 403; not completed: 409. replay contains persisted metadata and canonical A/B turns. historyJson remains a deprecated compatibility string; the top-level turns field remains a count.")
    @GetMapping("/matches/{id}") public MatchResponse match(@PathVariable Long id,HttpServletRequest request) {
        return MatchResponse.from(game.match(sessionIdentity.require(request).getId(),challenges.findById(id).orElseThrow(()->new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND,"Partita non trovata"))));
    }
}
