package com.wrinklewars.controllers;
import com.wrinklewars.security.*;

import com.wrinklewars.dto.*;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Exposes account profile, statistics, credits and account lifecycle operations.
 */
@RestController
@RequestMapping("/api")
public class ProfileController {
    private final SessionIdentityService sessionIdentity;
    private final AccountService account;
    private final AuthService auth;
    private final EconomyService economy;
    private final GameService game;
    private final CardInstanceRepository instances;
    private final CardCatalogRepository catalog;
    private final PackPurchaseRepository purchases;
    private final TradeRepository trades;
    public ProfileController(SessionIdentityService sessionIdentity,AccountService account,
        AuthService auth,EconomyService economy,GameService game,
        CardInstanceRepository instances,CardCatalogRepository catalog,
        PackPurchaseRepository purchases,TradeRepository trades) {
        this.sessionIdentity=sessionIdentity;this.account=account;this.auth=auth;this.economy=economy;
        this.game=game;this.instances=instances;this.catalog=catalog;this.purchases=purchases;this.trades=trades;
    }
    @GetMapping("/profile") public AuthResponse profile(HttpServletRequest req) {return AuthResponse.from(sessionIdentity.require(req));}
    @PatchMapping("/profile") public AuthResponse edit(@RequestBody Map<String,String> values,HttpServletRequest req) {
        return AuthResponse.from(account.profile(sessionIdentity.require(req),values.get("name"),values.get("surname"),values.get("displayName"),values.get("email")));
    }
    @PutMapping("/profile/password") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@RequestBody Map<String,String> body,HttpServletRequest req) {
        UserAccount user=sessionIdentity.require(req);
        auth.changePassword(user,body.get("currentPassword"),body.get("newPassword"));
        SessionIdentityService.bind(req,user);
    }
    @PostMapping("/profile/deactivate") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(HttpServletRequest req) {account.deactivate(sessionIdentity.require(req));req.getSession().invalidate();}
    @DeleteMapping("/profile") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestBody Map<String,String> body,HttpServletRequest req) {
        if(!"ELIMINA".equals(body.get("confirmation")))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Scrivi ELIMINA per confermare");
        account.delete(sessionIdentity.require(req));req.getSession().invalidate();
    }
    @GetMapping("/profile/stats") public Map<String,Object> stats(HttpServletRequest req) {
        int id=sessionIdentity.require(req).getId();
        var matches=game.matches(id);
        return Map.of("matches",matches.size(),"wins",matches.stream().filter(x -> "VITTORIA".equals(x.get("outcome"))).count(),
            "uniqueCards",instances.findByUserId(id).stream().map(CardInstance::getCardId).distinct().count(),"catalogSize",catalog.count());
    }
    @GetMapping("/credits") public Map<String,Object> credits(HttpServletRequest req) {
        UserAccount u=sessionIdentity.require(req);
        return Map.of("credits",u.getCreditBalance(),"rewardedMatchesToday",game.usedSlotsToday(u.getId()),"maxRewardedMatches",3);
    }
    @GetMapping("/streak") public Map<String,Object> streak(HttpServletRequest req) {
        UserAccount u=sessionIdentity.require(req);return Map.of("streak",u.getDailyStreak());
    }
    @GetMapping("/dashboard") public Map<String,Object> dashboard(HttpServletRequest req) {
        UserAccount u=sessionIdentity.require(req);int id=u.getId();
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("user",AuthResponse.from(u));out.put("streak",u.getDailyStreak());
        out.put("unopenedPacks",purchases.findByUserIdOrderByPurchasedAtDesc(id).stream().filter(x -> "UNOPENED".equals(x.getStatus())).count());
        out.put("matches",game.matches(id).stream().limit(5).toList());
        out.put("trades",trades.findAll().stream().filter(x -> Objects.equals(id,x.getSenderId())||Objects.equals(id,x.getRecipientId())).limit(5).toList());
        out.put("credits",u.getCreditBalance());out.put("rewardedMatchesToday",game.usedSlotsToday(id));
        return out;
    }
}
