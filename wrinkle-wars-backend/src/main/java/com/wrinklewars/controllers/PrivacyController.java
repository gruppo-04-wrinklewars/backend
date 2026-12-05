package com.wrinklewars.controllers;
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
    @GetMapping("/cookies") public Map<String,Object> get(HttpServletRequest req){
        int uid=identity.require(req).getId();
        var saved=preferences.findByUserId(uid);
        return Map.of("necessary",true,"analytics",saved.map(CookiePreference::isAnalytics).orElse(false),
            "marketing",saved.map(CookiePreference::isMarketing).orElse(false),"recorded",saved.isPresent());
    }
    @PutMapping("/cookies") @Transactional
    public Map<String,Object> save(@RequestBody Map<String,Object> body,HttpServletRequest req){
        int uid=identity.require(req).getId();
        if(!users.findForUpdate(uid).map(UserAccount::isActive).orElse(false))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED,"Account non disponibile");
        boolean a=Boolean.TRUE.equals(body.get("analytics")),m=Boolean.TRUE.equals(body.get("marketing"));
        CookiePreference stored=preferences.findByUserId(uid).orElse(null);
        if(stored==null)stored=new CookiePreference(uid,a,m);else stored.set(a,m);
        preferences.save(stored);
        history.save(new ConsentHistory(uid,a,m,a||m?"SALVATO":"DECLINED"));
        return get(req);
    }
    @GetMapping("/consents") public List<Map<String,Object>> consents(HttpServletRequest req){
        int uid=identity.require(req).getId();
        return history.findByUserIdOrderByRecordedAtDesc(uid).stream().map(x->Map.<String,Object>of(
            "id",x.getId(),"necessary",true,"analytics",x.isAnalytics(),"marketing",x.isMarketing(),
            "action",x.getAction(),"policyVersion",x.getPolicyVersion(),"date",x.getRecordedAt())).toList();
    }
}
