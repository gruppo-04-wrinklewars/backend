package com.wrinklewars.services;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import java.time.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Commit ledger entry and account balance in one optimistic-locking transaction. */
@Service
public class EconomyService {
    private final UserAccountRepository users;
    private final TransactionTypeRepository cardTypes;
    private final CreditTransactionRepository ledger;
    public static final ZoneId ROMA = ZoneId.of("Europe/Rome");
    public EconomyService(UserAccountRepository users, TransactionTypeRepository cardTypes, CreditTransactionRepository ledger) {
        this.users=users;this.cardTypes=cardTypes;this.ledger=ledger;
    }
    /** Returns earned credits for a Rome calendar date, including 23/25-hour DST days. */
    @Transactional(readOnly=true)
    public long dailyCredits(Integer userId, LocalDate date) {
        return ledger.sumDailyRewards(userId, date.atStartOfDay(ROMA).toInstant(),
            date.plusDays(1).atStartOfDay(ROMA).toInstant());
    }
    /**
     * Records a credit movement and applies the corresponding account balance change.
     */
    @Transactional
    public int recordTransaction(UserAccount user,int value,String type,Long challenge,Long purchase,Integer opponent) {
        return recordTransaction(user,value,type,challenge,purchase,opponent,null);
    }
    /**
     * Records a credit movement and applies the corresponding account balance change.
     */
    @Transactional
    public int recordTransaction(UserAccount user,int value,String type,Long challenge,Long purchase,Integer opponent,String description) {
        return recordAt(user,value,type,challenge,purchase,opponent,description,Instant.now());
    }
    /** Uses the same instant as the locked attendance update, even across midnight. */
    @Transactional
    public int recordDailyLogin(UserAccount user,Instant accessedAt) {
        return recordAt(user,3,"DAILY_LOGIN",null,null,null,null,accessedAt);
    }
    private int recordAt(UserAccount user,int value,String type,Long challenge,Long purchase,Integer opponent,String description,Instant occurredAt) {
        if(value==0) return user.getCreditBalance();
        long result = (long) user.getCreditBalance()+value;
        if(result<0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Crediti insufficienti");
        if(result>Integer.MAX_VALUE) throw new ResponseStatusException(HttpStatus.CONFLICT,"Limite crediti superato");
        TransactionType t=cardTypes.findAll().stream().filter(x->x.getName().equals(type)).findFirst()
            .orElseThrow(() -> new IllegalStateException("Causale non inizializzata: " + type));
        user.setCreditBalance((int)result);
        users.saveAndFlush(user);
        CreditTransaction trans=new CreditTransaction();
        trans.setUserId(user.getId()); trans.setTransactionTypeId(t.getId());trans.setAmount(value);
        trans.setChallengeId(challenge);trans.setPurchaseId(purchase);trans.setOpponentId(opponent);
        trans.setDescription(description);trans.setCreatedAt(occurredAt); ledger.save(trans);
        return (int)result;
    }
}
