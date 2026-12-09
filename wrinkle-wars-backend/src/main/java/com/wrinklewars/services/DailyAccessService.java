package com.wrinklewars.services;

import com.wrinklewars.dto.PlayerApiContracts.WeeklyAccess;
import com.wrinklewars.dto.PlayerApiContracts.WeeklyAccessDay;
import com.wrinklewars.repositories.UserDailyAccessRepository;
import com.wrinklewars.security.UserDailyAccess;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

/** Stores observed access dates without inferring an earlier attendance history. */
@Service
public class DailyAccessService {
    private final UserDailyAccessRepository access;
    public DailyAccessService(UserDailyAccessRepository access){this.access=access;}

    @Transactional(readOnly=true)
    public boolean recorded(Integer userId,LocalDate date){return access.existsByUserIdAndAccessDate(userId,date);}

    /** Caller holds the account write lock, or has just inserted the account in this transaction. */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordLocked(Integer userId,LocalDate date){
        if(!access.existsByUserIdAndAccessDate(userId,date))access.save(new UserDailyAccess(userId,date));
    }

    /** Returns the seven days of the requested Rome week, Monday first, without exposing other accounts. */
    @Transactional(readOnly=true)
    public WeeklyAccess week(Integer userId,LocalDate today){
        LocalDate start=today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var recorded=new HashSet<>(access.dates(userId,start,start.plusDays(7)));
        var days=IntStream.range(0,7).mapToObj(start::plusDays)
            .map(date->new WeeklyAccessDay(date.toString(),!date.isAfter(today)&&recorded.contains(date))).toList();
        return new WeeklyAccess(start.toString(),today.toString(),days);
    }
}
