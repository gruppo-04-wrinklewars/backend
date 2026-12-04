package com.wrinklewars.entities;
import jakarta.persistence.*;
import java.time.Instant;
/**
 * Stores a user's cookie preferences.
 */
@Entity @Table(name="cookie_preferences",uniqueConstraints=@UniqueConstraint(columnNames="user_id"))
public class CookiePreference {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="user_id",nullable=false,unique=true) private Integer userId;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="user_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name = "fk_cookie_preferences_user_id"))
    private UserAccount user;
    @Column(nullable=false) private boolean analytics;
    @Column(nullable=false) private boolean marketing;
    @Column(nullable=false) private Instant updatedAt;
    protected CookiePreference(){}
    public CookiePreference(Integer user,boolean analytics,boolean marketing){this.userId=user;set(analytics,marketing);}
    public void set(boolean a,boolean m){analytics=a;marketing=m;updatedAt=Instant.now();}
    public Long getId(){return id;}
    public boolean isAnalytics(){return analytics;}
    public boolean isMarketing(){return marketing;}
    public Instant getUpdatedAt(){return updatedAt;}
}
