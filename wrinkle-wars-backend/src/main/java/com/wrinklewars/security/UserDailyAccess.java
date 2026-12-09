package com.wrinklewars.security;

import com.wrinklewars.entities.UserAccount;
import jakarta.persistence.*;
import java.time.LocalDate;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Internal calendar observation, unique per account and Rome calendar date. */
@Entity
@Table(name="user_daily_access", uniqueConstraints=@UniqueConstraint(name="uk_daily_access_user_date",columnNames={"user_id","access_date"}))
@com.fasterxml.jackson.annotation.JsonIgnoreType
public class UserDailyAccess {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="user_id",nullable=false,updatable=false) private Integer userId;
    @Column(name="access_date",nullable=false,updatable=false) private LocalDate accessDate;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="user_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name="fk_daily_access_user"))
    @OnDelete(action=OnDeleteAction.CASCADE)
    private UserAccount owner;

    protected UserDailyAccess() {}
    public UserDailyAccess(Integer userId,LocalDate accessDate) {
        this.userId=java.util.Objects.requireNonNull(userId);
        this.accessDate=java.util.Objects.requireNonNull(accessDate);
    }
}
