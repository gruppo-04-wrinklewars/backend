package com.wrinklewars.entities;
import jakarta.persistence.*;
import java.time.Instant;
/**
 * Stores a player support request and its current state.
 */
@org.hibernate.annotations.Check(constraints="(type IN ('CONTACT','SUPPORT')) AND (status IN ('OPENED','IN_PROGRESS','RESOLVED','CLOSED')) AND (btrim(message) <> '')")
@Entity @Table(name="support_messages",indexes={@Index(name="idx_support_user",columnList="user_id,created_at"),@Index(name="idx_support_email",columnList="email,created_at")})
public class SupportMessage {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="user_id") private Integer userId;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="user_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name = "fk_support_messages_user_id"))
    private UserAccount user;
    @Column(nullable=false,length=16) private String type;
    @Column(nullable=false,length=100) private String name;
    @Column(nullable=false,length=254) private String email;
    @Column(nullable=false,length=130) private String subject;
    @Column(nullable=false,length=4000) private String message;
    @Column(nullable=false,length=20) private String status;
    @Column(nullable=false) private Instant createdAt;
    protected SupportMessage(){}
    public SupportMessage(Integer uid,String type,String name,String email,String subject,String body){
        userId=uid;this.type=type;this.name=name;this.email=email;this.subject=subject;
        message=body;status="OPENED";createdAt=Instant.now();
    }
    public Long getId(){return id;}
    public Integer getUserId(){return userId;}
    public String getName(){return name;}
    public String getEmail(){return email;}
    public String getType(){return type;}
    public String getSubject(){return subject;}
    public String getMessage(){return message;}
    public String getStatus(){return status;}
    public void setStatus(String status){this.status=status;}
    public Instant getCreatedAt(){return createdAt;}
}
