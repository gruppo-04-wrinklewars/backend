package com.wrinklewars.controllers;
import static com.wrinklewars.dto.PlayerApiContracts.*;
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
    private final ChallengeRepository challenges;
    private final SocialService social;
    private final RememberMeHttp remembered;
    private final DailyAccessService dailyAccess;
    public ProfileController(SessionIdentityService sessionIdentity,AccountService account,
        AuthService auth,EconomyService economy,GameService game,
        CardInstanceRepository instances,CardCatalogRepository catalog,
        PackPurchaseRepository purchases,ChallengeRepository challenges,SocialService social,RememberMeHttp remembered,DailyAccessService dailyAccess) {
        this.sessionIdentity=sessionIdentity;this.account=account;this.auth=auth;this.economy=economy;
        this.game=game;this.instances=instances;this.catalog=catalog;this.purchases=purchases;this.challenges=challenges;this.social=social;this.remembered=remembered;this.dailyAccess=dailyAccess;
    }
    @GetMapping("/profile") public AuthResponse profile(HttpServletRequest req) {return AuthResponse.from(sessionIdentity.require(req));}
    @PatchMapping("/profile") public AuthResponse edit(@RequestBody ProfileEditRequest values,HttpServletRequest req) {
        return AuthResponse.from(account.profile(sessionIdentity.require(req),values.name(),values.surname(),values.displayName(),values.email()));
    }
    @PutMapping("/profile/password") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@RequestBody PasswordChangeRequest body,HttpServletRequest req,HttpServletResponse res) {
        UserAccount user=sessionIdentity.require(req);
        user=auth.changePassword(user,body.currentPassword(),body.newPassword());
        SessionIdentityService.bind(req,user);
        remembered.clear(req,res);
        sessionIdentity.recordPresence(req,user);
    }
    @PostMapping("/profile/deactivate") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(HttpServletRequest req,HttpServletResponse res) {account.deactivate(sessionIdentity.require(req));req.getSession().invalidate();remembered.clear(req,res);}
    @DeleteMapping("/profile") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestBody AccountDeleteRequest body,HttpServletRequest req,HttpServletResponse res) {
        if(!"ELIMINA".equals(body.confirmation()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Scrivi ELIMINA per confermare");
        account.delete(sessionIdentity.require(req));req.getSession().invalidate();remembered.clear(req,res);
    }
    @GetMapping("/profile/stats") public ProfileStats stats(HttpServletRequest req) {
        int id=sessionIdentity.require(req).getId();
        return new ProfileStats(challenges.completedCount(id),challenges.wonCount(id),instances.uniqueModelCount(id),catalog.count());
    }
    @GetMapping("/credits") public CreditsResponse credits(HttpServletRequest req) {
        UserAccount u=sessionIdentity.require(req);
        return new CreditsResponse(u.getCreditBalance(),game.usedSlotsToday(u.getId()),com.wrinklewars.engine.RewardSlotPolicy.DAILY_LIMIT);
    }
    @GetMapping("/streak") public StreakResponse streak(HttpServletRequest req) {
        UserAccount u=sessionIdentity.require(req);return new StreakResponse(u.getDailyStreak());
    }
    @GetMapping("/dashboard") public DashboardResponse dashboard(HttpServletRequest req) {
        UserAccount u=sessionIdentity.require(req);int id=u.getId();
        var battles=game.history(id,0,HistoryPage.RECENT_LIMIT);
        var latestTrades=social.trades(id,0,HistoryPage.RECENT_LIMIT);
        LocalDate today=LocalDate.now(EconomyService.ROMA);
        return new DashboardResponse(AuthResponse.from(u),u.getDailyStreak(),
            purchases.countByUserIdAndStatus(id,"UNOPENED"),battles,
            latestTrades.stream().map(DashboardTrade::from).toList(),
            u.getCreditBalance(),game.usedSlotsToday(id),u.getBestStreak(),
            economy.dailyCredits(id,today),com.wrinklewars.engine.RewardSlotPolicy.DAILY_LIMIT,battles,latestTrades,dailyAccess.week(id,today));
    }
}
