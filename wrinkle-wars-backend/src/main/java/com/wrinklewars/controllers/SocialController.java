package com.wrinklewars.controllers;
import static com.wrinklewars.dto.PlayerApiContracts.*;
import com.wrinklewars.security.*;
import com.wrinklewars.dto.*;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Exposes player lookup, challenges, battle progress and card trade operations.
 */
@RestController
@RequestMapping("/api")
public class SocialController {
    private final SocialService social;
    private final MatchmakingService matchmaking;
    private final SessionIdentityService current;
    private final UserAccountRepository users;
    private final ChallengeRepository challenges;
    private final TradeRepository trades;
    public SocialController(SocialService social,SessionIdentityService current,
        UserAccountRepository users,ChallengeRepository challenges,TradeRepository trades,MatchmakingService matchmaking) {
        this.social=social;this.current=current;this.users=users;this.challenges=challenges;this.trades=trades;this.matchmaking=matchmaking;
    }
    @GetMapping("/users") public List<UserSummary> users(@RequestParam(defaultValue="") String nickname,HttpServletRequest request) {
        int id=current.require(request).getId();String term=nickname.trim().toLowerCase(Locale.ROOT);
        return users.findAll().stream().filter(UserAccount::isActive).filter(u->!u.isStaffSetupRequired()&&!u.isDeleted()).filter(u->u.getId()!=id)
            .filter(u -> !term.isBlank()&&u.getUsername().toLowerCase(Locale.ROOT).contains(term))
            .limit(20).map(UserSummary::from).toList();
    }
    @GetMapping("/users/{id}") public UserSummary userById(@PathVariable Integer id,HttpServletRequest request) {
        Integer sender=current.require(request).getId();
        if(sender.equals(id))throw new ResponseStatusException(HttpStatus.CONFLICT,"Non puoi scegliere te stesso");
        UserAccount user=users.findById(id).filter(u -> u.isActive()&&!u.isDeleted()&&!u.isStaffSetupRequired())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Giocatore non trovato"));
        return UserSummary.from(user);
    }
    @GetMapping("/challenges") public List<ChallengeResponse> challenges(HttpServletRequest request) {return social.challenges(current.require(request).getId());}
    @GetMapping("/challenges/{id}") public ChallengeResponse challenge(@PathVariable Long id,HttpServletRequest request) {
        Integer currentId=current.require(request).getId();Challenge s=challenges.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Sfida non trovata"));
        if(!currentId.equals(s.getChallengerId())&&!currentId.equals(s.getOpponentId()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return social.challengeResponse(s);
    }
    /** Returns elapsed turns in canonical challenger/opponent order, without a premature result. */
    @io.swagger.v3.oas.annotations.Operation(summary="Participant battle progress",description="IN_PROGRESS is virtual; COMPLETED appears only after settlement. Only elapsed turns are returned, in canonical A/B order. Use isChallenger to orient them. outcome, winnerId and reason are absent until completion.")
    @GetMapping("/challenges/{id}/progress") public BattleProgress progress(@PathVariable Long id,HttpServletRequest request) {
        return BattleProgress.from(social.battleProgress(current.require(request).getId(),id));
    }
    @PostMapping("/challenges") public ChallengeResponse send(@RequestBody ChallengeRequest payload,HttpServletRequest request) {
        if(payload.mode()!=null&&!"BASE".equalsIgnoreCase(payload.mode().toString()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Acciacchi in arrivo");
        return social.sendChallenge(current.require(request).getId(),integer(payload.recipientId()),longVal(payload.deckId()));
    }
    @PostMapping("/challenges/automatic") public ChallengeResponse automatic(@RequestBody AutomaticChallengeRequest payload,HttpServletRequest request) {
        if(payload.mode()!=null&&!"BASE".equalsIgnoreCase(payload.mode().toString()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Acciacchi in arrivo");
        return matchmaking.send(current.require(request).getId(),longVal(payload.deckId()));
    }
    @PostMapping({"/challenges/{id}/reject","/challenges/{id}/decline"})
    public ChallengeResponse reject(@PathVariable Long id,HttpServletRequest request) {return social.rejectChallenge(current.require(request).getId(),id,false);}
    @PostMapping("/challenges/{id}/cancel") public ChallengeResponse cancel(@PathVariable Long id,HttpServletRequest request) {
        return social.rejectChallenge(current.require(request).getId(),id,true);
    }
    @PostMapping("/challenges/{id}/accept") public ChallengeResponse accept(@PathVariable Long id,@RequestBody ChallengeAcceptRequest payload,HttpServletRequest request) {
        return social.acceptChallenge(current.require(request).getId(),id,longVal(payload.deckId()));
    }
    /** Lists exchangeable quantities; only the owner receives a physical instance identifier. */
    @io.swagger.v3.oas.annotations.Operation(summary="Consult available trade cards", description="Authenticated active players only. Other players expose cardId and quantity; instanceId is omitted. Own cards include an eligible instanceId. Availability is advisory and does not reserve cards.")
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="200",description="Available card models",content=@io.swagger.v3.oas.annotations.media.Content(array=@io.swagger.v3.oas.annotations.media.ArraySchema(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=TradableCardResponse.class)))),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="401",description="Authentication required or session revoked"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="403",description="Account inactive or staff setup required"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode="404",description="Player not found or unavailable")
    })
    @GetMapping("/users/{id}/tradable-cards") public List<TradableCardResponse> tradable(@PathVariable Integer id,HttpServletRequest request) {
        return social.tradableFor(current.require(request).getId(),id);
    }
    @io.swagger.v3.oas.annotations.Operation(summary="Participant trade history",description="All statuses, ordered by createdAt DESC, id DESC. Page is zero-based; limit defaults to 20 (1–100). Only the participant's visible physical copies are returned.")
    @GetMapping("/trades") public List<TradeResponse> trades(@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int limit,HttpServletRequest request) {return social.trades(current.require(request).getId(),page,limit);}
    @GetMapping("/trades/{id}") public TradeResponse trade(@PathVariable Long id,HttpServletRequest request) {
        Integer uid=current.require(request).getId();Trade s=trades.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Scambio non trovato"));
        if(!uid.equals(s.getRecipientId())&&!uid.equals(s.getSenderId()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return social.response(s,uid);
    }
    /** Submits the complete one-for-one proposal; only the offered copy is reserved. */
    @io.swagger.v3.oas.annotations.Operation(summary="Send a complete card trade proposal", description="offeredCardId is the sender's physical copy; requestedCardId is the recipient's card model. Only the recipient may accept or reject. The proposal expires after 72 hours.")
    @PostMapping("/trades") public TradeResponse sendTrade(@jakarta.validation.Valid @RequestBody TradeRequest payload,HttpServletRequest request) {
        return social.sendTrade(current.require(request).getId(),payload.recipientId(),payload.offeredCardId(),payload.requestedCardId());
    }
    @PostMapping({"/trades/{id}/reject","/trades/{id}/decline"})
    public TradeResponse decline(@PathVariable Long id,HttpServletRequest request) {
        return social.rejectTrade(current.require(request).getId(),id,false);
    }
    @PostMapping("/trades/{id}/cancel") public TradeResponse cancelTrade(@PathVariable Long id,HttpServletRequest request) {
        return social.rejectTrade(current.require(request).getId(),id,true);
    }
    @io.swagger.v3.oas.annotations.Operation(summary="Accept a complete trade proposal", description="Only the recipient can accept. The server selects an eligible physical copy of the requested model. HTTP 409 means the trade is no longer available or a card cannot be exchanged; no partial transfer occurs.")
    @PostMapping("/trades/{id}/accept")
    public TradeResponse acceptTrade(@PathVariable Long id,HttpServletRequest request) {
        return social.acceptTrade(current.require(request).getId(),id);
    }
    private static Integer integer(Object x){try{return Integer.valueOf(x.toString());}catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"ID non valido");}}
    private static Long longVal(Object x){try{return Long.valueOf(x.toString());}catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"ID non valido");}}
}
