package com.wrinklewars;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import com.wrinklewars.services.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

/** Independent, committed PostgreSQL transactions compete for the same trade and requested copy. */
@SpringBootTest @ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="WW_BE32_DB_TEST",matches="true")
class DirectTradeConcurrencyPostgresTest {
    @Autowired AuthService auth;
    @Autowired SocialService social;
    @Autowired CardInstanceRepository cards;
    @Autowired CardCatalogRepository catalog;
    @Autowired TradeRepository trades;
    @Autowired CardTransferRepository transfers;
    @Autowired AcceptedTradeCardRepository accepted;
    @Autowired NotificationService notifications;
    private UserAccount player(){String k="be95race_"+UUID.randomUUID().toString().replace("-","");return auth.register(k+"@example.org",k,"Test","Player","LocalTest123!");}
    private List<Integer> unused(UserAccount u){var owned=cards.findByUserId(u.getId()).stream().map(CardInstance::getCardId).collect(java.util.stream.Collectors.toSet());return catalog.findAll().stream().map(CardCatalog::getId).filter(id->!owned.contains(id)).sorted().toList();}
    private CardInstance copy(UserAccount u,int model){return cards.saveAndFlush(new CardInstance(u.getId(),model));}
    private long send(UserAccount a,UserAccount b,CardInstance offered,CardInstance requested){return social.sendTrade(a.getId(),b.getId(),offered.getId(),requested.getCardId()).id();}
    private long countTransfers(long tradeId){return transfers.findAll().stream().filter(t->Objects.equals(tradeId,t.getTradeId())).count();}
    private long notice(UserAccount u,long id){return notifications.list(u.getId(),0,100,false).items().stream().filter(n->n.type()==NotificationType.TRADE_ACCEPTED&&Objects.equals(id,n.tradeId())).count();}
    private boolean accept(int recipient,long id) {
        try{social.acceptTrade(recipient,id);return true;}catch(ResponseStatusException ex){assertEquals(HttpStatus.CONFLICT,ex.getStatusCode());return false;}
    }
    private List<Boolean> race(Callable<Boolean> first,Callable<Boolean> second) throws Exception {
        var ready=new CountDownLatch(2);var go=new CountDownLatch(1);
        try(var executor=Executors.newFixedThreadPool(2)) {
            var a=executor.submit(()->{ready.countDown();if(!go.await(10,TimeUnit.SECONDS))throw new TimeoutException();return first.call();});
            var b=executor.submit(()->{ready.countDown();if(!go.await(10,TimeUnit.SECONDS))throw new TimeoutException();return second.call();});
            assertTrue(ready.await(10,TimeUnit.SECONDS));go.countDown();return List.of(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS));
        }
    }
    @Test void simultaneousAcceptanceOfOneTradeTransfersExactlyOnce() throws Exception {
        var a=player();var b=player();var model=unused(b);var first=copy(a,model.get(1));var second=copy(b,model.getFirst());long id=send(a,b,first,second);
        var result=race(()->accept(b.getId(),id),()->accept(b.getId(),id));assertEquals(1,result.stream().filter(Boolean::booleanValue).count());
        assertEquals("ACCEPTED",trades.findById(id).orElseThrow().getStatus());assertEquals(2,countTransfers(id));assertEquals(1,accepted.findByTradeId(id).size());
        assertEquals(a.getId(),cards.findById(second.getId()).orElseThrow().getUserId());assertEquals(b.getId(),cards.findById(first.getId()).orElseThrow().getUserId());assertEquals(1,notice(a,id));assertEquals(1,notice(b,id));
    }
    @Test void twoProposalsCannotTakeTheSameRequestedCopy() throws Exception {
        var a=player();var b=player();var c=player();var models=unused(b);
        var first=copy(a,models.get(1));var third=copy(c,models.get(2));var only=copy(b,models.getFirst());
        long id1=send(a,b,first,only),id2=send(c,b,third,only);
        assertEquals("AVAILABLE",cards.findById(only.getId()).orElseThrow().getStatus());
        var result=race(()->accept(b.getId(),id1),()->accept(b.getId(),id2));assertEquals(1,result.stream().filter(Boolean::booleanValue).count());
        long won=result.getFirst()?id1:id2,lost=result.getFirst()?id2:id1;var winner=result.getFirst()?a:c;var loser=result.getFirst()?c:a;
        long losingCopy=result.getFirst()?third.getId():first.getId();
        assertEquals("ACCEPTED",trades.findById(won).orElseThrow().getStatus());assertEquals("PENDING",trades.findById(lost).orElseThrow().getStatus());
        assertEquals(2,countTransfers(won));assertEquals(0,countTransfers(lost));assertTrue(accepted.findByTradeId(lost).isEmpty());
        assertEquals(winner.getId(),cards.findById(only.getId()).orElseThrow().getUserId());assertEquals(loser.getId(),cards.findById(losingCopy).orElseThrow().getUserId());assertEquals("LOCKED_TRADE",cards.findById(losingCopy).orElseThrow().getStatus());
        assertEquals(1,notice(b,won));assertEquals(0,notice(b,lost));social.rejectTrade(b.getId(),lost,false);assertEquals("AVAILABLE",cards.findById(losingCopy).orElseThrow().getStatus());
    }
}
