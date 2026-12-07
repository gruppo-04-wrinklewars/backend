package com.wrinklewars.security;

import com.wrinklewars.entities.UserAccount;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Internal device credential. The selector is public; only hashes of secrets are persisted. */
@Entity
@Table(name="remember_me_tokens", indexes={@Index(name="idx_remember_user",columnList="user_id"),
    @Index(name="idx_remember_expiry",columnList="expires_at")})
@com.fasterxml.jackson.annotation.JsonIgnoreType
public class RememberMeToken {
    @Id private UUID id;
    @Column(name="user_id",nullable=false) private Integer userId;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="user_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name="fk_remember_user"))
    @OnDelete(action=OnDeleteAction.CASCADE)
    private UserAccount owner;
    @Column(name="token_hash",length=64,nullable=false) private String tokenHash;
    @Column(length=64) private String previousHash;
    private Instant previousValidUntil;
    @Column(length=64,nullable=false) private String credentialStamp;
    @Column(nullable=false) private Instant createdAt;
    @Column(nullable=false) private Instant expiresAt;
    private Instant lastUsedAt;

    protected RememberMeToken() {}
    public RememberMeToken(UUID id,Integer userId,String hash,String stamp,Instant now,Instant expiry) {
        this.id=id;this.userId=userId;this.tokenHash=hash;this.credentialStamp=stamp;
        this.createdAt=now;this.expiresAt=expiry;
    }
    public UUID id(){return id;}
    public Integer userId(){return userId;}
    public String tokenHash(){return tokenHash;}
    public String previousHash(){return previousHash;}
    public Instant previousValidUntil(){return previousValidUntil;}
    public String credentialStamp(){return credentialStamp;}
    public Instant expiresAt(){return expiresAt;}
    /** Move to a fresh independent secret without changing the absolute expiration. */
    public void rotate(String hash,Instant now,Instant graceUntil){
        previousHash=tokenHash;previousValidUntil=graceUntil;tokenHash=hash;lastUsedAt=now;
    }
    public void used(Instant now){lastUsedAt=now;}
}
