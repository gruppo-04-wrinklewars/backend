package com.wrinklewars.entities;
import jakarta.persistence.*;
import java.time.Instant;
/**
 * Records changes to consent preferences.
 */
@Entity @Table(name="consent_history",indexes=@Index(name="idx_consents_user_date",columnList="user_id,recorded_at"))
public class ConsentHistory {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="user_id",nullable=false) private Integer userId;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="user_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name = "fk_consent_history_user_id"))
    private UserAccount user;
    @Column(nullable=false) private boolean analytics;
    @Column(nullable=false) private boolean marketing;
    @Column(nullable=false,length=16) private String action;
    @Column(nullable=false,length=20) private String policyVersion;
    @Column(nullable=false) private Instant recordedAt;
    protected ConsentHistory(){}
    public ConsentHistory(Integer user,boolean a,boolean m,String action){
        userId=user;analytics=a;marketing=m;this.action=action;
        policyVersion="v1";recordedAt=Instant.now();
    }
    public Long getId(){return id;}
    public boolean isAnalytics(){return analytics;}
    public boolean isMarketing(){return marketing;}
    public String getAction(){return action;}
    public String getPolicyVersion(){return policyVersion;}
    public Instant getRecordedAt(){return recordedAt;}
}
