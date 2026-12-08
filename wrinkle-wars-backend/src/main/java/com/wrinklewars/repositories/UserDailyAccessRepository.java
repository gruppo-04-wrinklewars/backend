package com.wrinklewars.repositories;

import com.wrinklewars.security.UserDailyAccess;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Private attendance data; all writes are serialized by the owning account lock. */
public interface UserDailyAccessRepository extends JpaRepository<UserDailyAccess,Long> {
    boolean existsByUserIdAndAccessDate(Integer userId,LocalDate accessDate);
    @Query("select a.accessDate from UserDailyAccess a where a.userId=:uid and a.accessDate>=:from and a.accessDate<:until order by a.accessDate")
    List<LocalDate> dates(@Param("uid") Integer userId,@Param("from") LocalDate from,@Param("until") LocalDate until);
}
