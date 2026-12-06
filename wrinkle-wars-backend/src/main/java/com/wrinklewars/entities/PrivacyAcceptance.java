package com.wrinklewars.entities;
import jakarta.persistence.*;
import java.time.Instant;
/** Historical evidence of policy acknowledgements recorded before registration no longer required them. */
@Entity @Table(name="privacy_acceptances", uniqueConstraints=@UniqueConstraint(name="uq_privacy_user", columnNames="user_id"))
@org.hibernate.annotations.Check(constraints="privacy_read = true AND data_processing_accepted = true")
public class PrivacyAcceptance {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="user_id",nullable=false,unique=true) private Integer userId;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id",insertable=false,updatable=false,
       foreignKey=@ForeignKey(name = "fk_privacy_acceptances_user_id")) private UserAccount user;
    @Column(nullable=false) private boolean privacyRead;
    @Column(nullable=false) private boolean dataProcessingAccepted;
    @Column(nullable=false,length=32) private String policyVersion;
    @Column(nullable=false) private Instant acceptedAt;
    protected PrivacyAcceptance() {}
    public PrivacyAcceptance(Integer userId,String acceptedVersion){this.userId=userId;this.privacyRead=true;
       this.dataProcessingAccepted=true;this.policyVersion=acceptedVersion;this.acceptedAt=Instant.now();}
    public Long getId(){return id;}
    public Integer getUserId(){return userId;}
    public boolean isPrivacyRead(){return privacyRead;}
    public boolean isDataProcessingAccepted(){return dataProcessingAccepted;}
    public String getPolicyVersion(){return policyVersion;}
    public Instant getAcceptedAt(){return acceptedAt;}
}
