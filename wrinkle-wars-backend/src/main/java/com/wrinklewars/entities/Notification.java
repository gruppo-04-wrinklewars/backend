package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Persistent per-account inbox item; event keys are internal idempotency identifiers. */
@Entity
@Table(name="notifications", uniqueConstraints=@UniqueConstraint(name="uq_notification_event", columnNames={"user_id","event_key"}), indexes={
    @Index(name="idx_notification_user_date",columnList="user_id, created_at DESC, id DESC"),
    @Index(name="idx_notification_user_read_date",columnList="user_id, is_read, created_at DESC, id DESC"),
    @Index(name="idx_notification_actor",columnList="actor_id"),
    @Index(name="idx_notification_challenge",columnList="challenge_id"),
    @Index(name="idx_notification_trade",columnList="trade_id"),
    @Index(name="idx_notification_publication",columnList="publication_id")})
@Check(constraints="((is_read AND read_at IS NOT NULL AND read_at >= created_at) OR (NOT is_read AND read_at IS NULL)) AND (num_nonnulls(challenge_id, trade_id, publication_id) <= 1)")
public class Notification {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="user_id",nullable=false,updatable=false) private Integer userId;
    @Column(name="actor_id") private Integer actorId;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=40,updatable=false) private NotificationType type;
    @Column(nullable=false,length=150,updatable=false) private String title;
    @Column(nullable=false,columnDefinition="text",updatable=false) private String message;
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name="is_read",nullable=false) private boolean read;
    @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
    @Column(name="read_at") private Instant readAt;
    @Column(name="challenge_id") private Long challengeId;
    @Column(name="trade_id") private Long tradeId;
    @Column(name="publication_id") private Integer publicationId;
    @Column(name="event_key",nullable=false,length=100,updatable=false) private String eventKey;

    @ManyToOne(fetch=FetchType.LAZY,optional=false)
    @JoinColumn(name="user_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name="fk_notification_user"))
    @OnDelete(action=OnDeleteAction.CASCADE) private UserAccount userReference;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="actor_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name="fk_notification_actor"))
    @OnDelete(action=OnDeleteAction.SET_NULL) private UserAccount actorReference;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="challenge_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name="fk_notification_challenge"))
    @OnDelete(action=OnDeleteAction.SET_NULL) private Challenge challengeReference;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="trade_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name="fk_notification_trade"))
    @OnDelete(action=OnDeleteAction.SET_NULL) private Trade tradeReference;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="publication_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name="fk_notification_publication"))
    @OnDelete(action=OnDeleteAction.SET_NULL) private StaticPage publicationReference;

    protected Notification() {}
    public Long getId() { return id; }
    public Integer getUserId() { return userId; }
    public Integer getActorId() { return actorId; }
    public String getActorName() { return actorReference == null || actorReference.isDeleted() ? null : actorReference.getUsername(); }
    public NotificationType getType() { return type; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public boolean isRead() { return read; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
    public Long getChallengeId() { return challengeId; }
    public Long getTradeId() { return tradeId; }
    public Integer getPublicationId() { return publicationId; }
}
