package com.wrinklewars.security;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.UserAccountRepository;
import com.wrinklewars.services.RememberMeService;
import jakarta.servlet.http.*;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** HTTP adapter for private device credentials. Restores only through identity resolution, including optional support submission. */
@Component
public class RememberMeHttp {
    public static final String COOKIE="WW_REMEMBER_ME";
    public static final String DEVICE=SessionIdentityService.KEY+".device";
    private final RememberMeService remember;
    private final UserAccountRepository users;
    private final boolean secure;
    public RememberMeHttp(RememberMeService remember,UserAccountRepository users,
        @Value("${server.servlet.session.cookie.secure:false}") boolean secure) {
        this.remember=remember;this.users=users;this.secure=secure;
    }
    /** Reject ambiguous duplicate cookies instead of choosing one arbitrarily. */
    private static String bearer(HttpServletRequest request) {
        Cookie[] cookies=request.getCookies();String value=null;boolean found=false;
        if(cookies!=null)for(Cookie cookie:cookies)if(COOKIE.equals(cookie.getName())) {
            if(found)return null;found=true;value=cookie.getValue();
        }
        return value;
    }
    private static boolean hasCookie(HttpServletRequest request) {
        Cookie[] cookies=request.getCookies();
        if(cookies!=null)for(Cookie cookie:cookies)if(COOKIE.equals(cookie.getName()))return true;
        return false;
    }
    private void write(HttpServletRequest request,HttpServletResponse response,String value,long seconds) {
        String header=ResponseCookie.from(COOKIE,value)
            .httpOnly(true).secure(secure||request.isSecure()).sameSite("Lax").path("/api")
            .maxAge(seconds).build().toString();
        // A terminal account action may follow restoration in the same request.
        // Replace only our own header, preserving the servlet session cookie.
        var existing=response.getHeaders(HttpHeaders.SET_COOKIE);
        if(existing.stream().anyMatch(h->h.startsWith(COOKIE+"="))) {
            var others=existing.stream().filter(h->!h.startsWith(COOKIE+"=")).toList();
            response.setHeader(HttpHeaders.SET_COOKIE,header);
            for(String other:others)response.addHeader(HttpHeaders.SET_COOKIE,other);
        }else response.addHeader(HttpHeaders.SET_COOKIE,header);
        response.setHeader(HttpHeaders.CACHE_CONTROL,"no-store");
    }
    private void issueCookie(HttpServletRequest req,HttpServletResponse res,String value,Instant expiry) {
        // Round down to seconds so the cookie never outlives the database deadline.
        long seconds=Duration.between(Instant.now(),expiry).getSeconds();
        if(seconds>0)write(req,res,value,seconds);
    }
    /** Explicit account operations may clear the cookie. Invalid passive restores must not. */
    public void clear(HttpServletRequest req,HttpServletResponse res){write(req,res,"",0);}
    private void revokeCurrent(HttpServletRequest req) {
        HttpSession session=req.getSession(false);
        if(session!=null) {
            Object uid=session.getAttribute(SessionIdentityService.KEY);
            Object device=session.getAttribute(DEVICE);
            if(uid instanceof Integer id&&device instanceof UUID deviceId) {
                UserAccount user=users.findById(id).orElse(null);
                if(user!=null&&SessionIdentityService.stamp(user).equals(session.getAttribute(SessionIdentityService.STAMP)))
                    remember.revokeDevice(id,deviceId);
            }
        }
        // Cookie-only logout is also supported after the short HTTP session is lost.
        remember.revokeCookie(bearer(req));
    }
    /** Password login or registration: replace any previous browser device, never remember staff. */
    public void start(HttpServletRequest req,HttpServletResponse res,UserAccount user,boolean optedIn) {
        HttpSession previous=req.getSession(false);
        boolean hadDevice=hasCookie(req)||(previous!=null&&previous.getAttribute(DEVICE)!=null);
        if(hadDevice)revokeCurrent(req);
        var issued=optedIn?remember.issue(user):java.util.Optional.<RememberMeService.Issued>empty();
        SessionIdentityService.bind(req,user);
        if(issued.isPresent()) {
            var device=issued.get();req.getSession(false).setAttribute(DEVICE,device.deviceId());
            issueCookie(req,res,device.token(),device.expiresAt());
        }else if(hadDevice)clear(req,res);
    }
    /** Called only by SessionIdentityService after the security chain (including CSRF). */
    public UserAccount restore(HttpServletRequest request) {
        if(!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes))return null;
        HttpServletResponse response=attributes.getResponse();
        if(response==null||response.isCommitted())return null;
        String cookie=bearer(request);if(cookie==null)return null;
        var restored=remember.restore(cookie).orElse(null);if(restored==null)return null;
        SessionIdentityService.bind(request,restored.user());
        request.getSession(false).setAttribute(DEVICE,restored.deviceId());
        // A grace response must never replace or clear the remembered-device cookie.
        if(restored.replacement()!=null)issueCookie(request,response,restored.replacement(),restored.expiresAt());
        response.setHeader(HttpHeaders.CACHE_CONTROL,"no-store");
        return restored.user();
    }
    /** Every remembered session remains subject to device revocation and its absolute deadline. */
    public boolean active(UserAccount user,Object device) {
        return device==null||(device instanceof UUID id&&remember.deviceActive(user,id));
    }
    /** Do not authenticate on logout; revoke the verified device and invalidate this session. */
    public void logout(HttpServletRequest req,HttpServletResponse res) {
        revokeCurrent(req);HttpSession session=req.getSession(false);if(session!=null)session.invalidate();clear(req,res);
    }
}
