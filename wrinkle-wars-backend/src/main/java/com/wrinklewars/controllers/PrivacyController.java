package com.wrinklewars.controllers;
import static com.wrinklewars.dto.PlayerApiContracts.*;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.SessionIdentityService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/**
 * Exposes cookie preferences and consent history for the authenticated account.
 */
@RestController @RequestMapping("/api/privacy")
public class PrivacyController {
    private final SessionIdentityService identity;
    private final CookiePreferenceRepository preferences;
    private final ConsentHistoryRepository history;
    private final UserAccountRepository users;
    public PrivacyController(SessionIdentityService i,CookiePreferenceRepository p,ConsentHistoryRepository h,UserAccountRepository users){identity=i;preferences=p;history=h;this.users=users;}
    @GetMapping("/cookies") public CookieResponse get(HttpServletRequest req){
        int uid=identity.require(req).getId();
        var saved=preferences.findByUserId(uid);
        return new CookieResponse(true,saved.map(CookiePreference::isAnalytics).orElse(false),
            saved.map(CookiePreference::isMarketing).orElse(false),saved.isPresent());
    }
    @PutMapping("/cookies") @Transactional
    public CookieResponse save(@RequestBody CookieRequest body,HttpServletRequest req){
        int uid=identity.require(req).getId();
        if(!users.findForUpdate(uid).map(UserAccount::isActive).orElse(false))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED,"Account non disponibile");
        boolean a=Boolean.TRUE.equals(body.analytics()),m=Boolean.TRUE.equals(body.marketing());
        CookiePreference stored=preferences.findByUserId(uid).orElse(null);
        if(stored==null)stored=new CookiePreference(uid,a,m);else stored.set(a,m);
        preferences.save(stored);
        history.save(new ConsentHistory(uid,a,m,a||m?"SALVATO":"DECLINED"));
        return get(req);
    }
    @GetMapping("/consents") public List<ConsentResponse> consents(HttpServletRequest req){
        int uid=identity.require(req).getId();
        return history.findByUserIdOrderByRecordedAtDesc(uid).stream().map(x->new ConsentResponse(x.getId(),true,x.isAnalytics(),x.isMarketing(),x.getAction(),x.getPolicyVersion(),x.getRecordedAt())).toList();
    }
}
