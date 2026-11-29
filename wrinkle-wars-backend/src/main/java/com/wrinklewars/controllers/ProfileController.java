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
    @GetMapping("/credits") public Map<String,Object> credits(HttpServletRequest req) {
        UserAccount u=sessionIdentity.require(req);
        return Map.of("credits",u.getCreditBalance(),"rewardedMatchesToday",game.usedSlotsToday(u.getId()),"maxRewardedMatches",3);
    }
    @GetMapping("/streak") public Map<String,Object> streak(HttpServletRequest req) {
        UserAccount u=sessionIdentity.require(req);return Map.of("streak",u.getDailyStreak());
    }
}
