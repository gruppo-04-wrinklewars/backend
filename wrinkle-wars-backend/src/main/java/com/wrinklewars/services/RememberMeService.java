package com.wrinklewars.services;

import com.wrinklewars.entities.UserAccount;
import com.wrinklewars.repositories.*;
import com.wrinklewars.security.RememberMeToken;
import com.wrinklewars.security.SessionIdentityService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Durable player-device credentials used by the private HTTP identity adapter. */
@Service
public class RememberMeService {
    public static final Duration LIFETIME=Duration.ofDays(30);
    public static final Duration ROTATION_GRACE=Duration.ofSeconds(5);
    private final SecureRandom random=new SecureRandom();
    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final RememberMeTokenRepository tokens;
    private final AuthService auth;
    private final EntityManager em;
    public RememberMeService(UserAccountRepository users,RoleRepository roles,RememberMeTokenRepository tokens,AuthService auth,EntityManager em){
        this.users=users;this.roles=roles;this.tokens=tokens;this.auth=auth;this.em=em;
    }
    /** Transient cookie payloads must never be serialized into public JSON or logged. */
    @com.fasterxml.jackson.annotation.JsonIgnoreType
    public record Issued(UUID deviceId,String token,Instant expiresAt) {
        @Override public String toString(){return "Remembered device issuance [redacted]";}
    }
    @com.fasterxml.jackson.annotation.JsonIgnoreType
    public record Restored(UserAccount user,UUID deviceId,String replacement,Instant expiresAt) {
        @Override public String toString(){return "Remembered device restoration [redacted]";}
    }
    private record Parsed(UUID id,String hash) {}
    private static String hash(String value){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII)));}
        catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException("SHA-256 unavailable",ex);}
    }
    private static boolean equal(String a,String b){
        return a!=null&&b!=null&&MessageDigest.isEqual(a.getBytes(StandardCharsets.US_ASCII),b.getBytes(StandardCharsets.US_ASCII));
    }
    private String secret(UUID id){
        byte[] bytes=new byte[32];random.nextBytes(bytes);
        return id+"."+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    private static Parsed parse(String value){
        if(value==null||!value.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.[A-Za-z0-9_-]{43}"))return null;
        return new Parsed(UUID.fromString(value.substring(0,36)),hash(value));
    }
    private UserAccount lockAccount(Integer id){
        var user=users.findForUpdate(id).orElse(null);
        if(user!=null)em.refresh(user,LockModeType.PESSIMISTIC_WRITE);
        return user;
    }
    private boolean eligible(UserAccount user){
        return user!=null&&user.isActive()&&!user.isDeleted()&&!user.isStaffSetupRequired()&&
            roles.findById(user.getRoleId()).map(r->"USER".equalsIgnoreCase(r.getName())).orElse(false);
    }
    /** Only call after successful password authentication. Recheck the locked account before issuing. */
    @Transactional
    public Optional<Issued> issue(UserAccount authenticated){
        String stamp=SessionIdentityService.stamp(authenticated);
        UserAccount user=lockAccount(authenticated.getId());
        if(!eligible(user)||!equal(stamp,SessionIdentityService.stamp(user)))return Optional.empty();
        Instant now=Instant.now(),expiry=now.plus(LIFETIME);UUID id=UUID.randomUUID();String value=secret(id);
        tokens.saveAndFlush(new RememberMeToken(id,user.getId(),hash(value),stamp,now,expiry));
        return Optional.of(new Issued(id,value,expiry));
    }
    /** A scalar selector lookup avoids locking the token before its account. */
    private UserAccount lockOwner(Parsed p){
        return tokens.ownerId(p.id()).map(this::lockAccount).orElse(null);
    }
    private static boolean previousAccepted(RememberMeToken token,Parsed p,Instant now){
        return token.previousValidUntil()!=null&&now.isBefore(token.previousValidUntil())&&equal(token.previousHash(),p.hash());
    }
    /** Restore one device transactionally; a grace replay must not emit a replacement cookie. */
    @Transactional
    public Optional<Restored> restore(String cookie){
        Parsed p=parse(cookie);if(p==null)return Optional.empty();
        UserAccount user=lockOwner(p);if(!eligible(user))return Optional.empty();
        RememberMeToken token=tokens.findForUpdate(p.id()).orElse(null);
        Instant now=Instant.now();
        if(token==null||!Objects.equals(token.userId(),user.getId())||!now.isBefore(token.expiresAt())||
            !equal(token.credentialStamp(),SessionIdentityService.stamp(user)))return Optional.empty();
        boolean current=equal(token.tokenHash(),p.hash());
        if(!current&&!previousAccepted(token,p,now))return Optional.empty();
        String replacement=null;
        // A new generation is never created during its predecessor's grace interval.
        if(current&&(token.previousValidUntil()==null||!now.isBefore(token.previousValidUntil()))){
            replacement=secret(token.id());token.rotate(hash(replacement),now,now.plus(ROTATION_GRACE));
        }else token.used(now);
        auth.recordRememberedLogin(user);
        tokens.saveAndFlush(token);
        return Optional.of(new Restored(user,token.id(),replacement,token.expiresAt()));
    }
    /** Revoke a verified current cookie (or its still-valid grace predecessor), never a guessed selector. */
    @Transactional
    public void revokeCookie(String cookie){
        Parsed p=parse(cookie);if(p==null)return;
        UserAccount user=lockOwner(p);if(user==null)return;
        RememberMeToken token=tokens.findForUpdate(p.id()).orElse(null);
        if(token!=null&&Objects.equals(user.getId(),token.userId())&&
            (equal(token.tokenHash(),p.hash())||previousAccepted(token,p,Instant.now())))tokens.delete(token);
    }
    /** Call only with a verified session identity; a device belonging to another account is never revoked. */
    @Transactional
    public void revokeDevice(Integer userId,UUID deviceId){
        if(deviceId==null||lockAccount(userId)==null)return;
        tokens.findForUpdate(deviceId).filter(t->userId.equals(t.userId())).ifPresent(tokens::delete);
    }
    /** Used by remembered sessions to enforce absolute expiry and device revocation. */
    @Transactional(readOnly=true)
    public boolean deviceActive(UserAccount user,UUID deviceId){
        return deviceId!=null&&eligible(user)&&tokens.existsByIdAndUserIdAndCredentialStampAndExpiresAtAfter(
            deviceId,user.getId(),SessionIdentityService.stamp(user),Instant.now());
    }
    /** Expired secrets are removed periodically; no account or credential data is logged. */
    @Scheduled(initialDelay=3600000,fixedDelay=3600000)
    @Transactional
    public int purgeExpired(){return tokens.deleteExpired(Instant.now());}
}
