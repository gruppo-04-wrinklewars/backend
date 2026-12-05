package com.wrinklewars.services;

import com.wrinklewars.dto.NotificationResponse;
import com.wrinklewars.entities.NotificationType;
import com.wrinklewars.repositories.NotificationRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Persistent inbox and transaction-bound event delivery, deduplicated by PostgreSQL. */
@Service
public class NotificationService {
    private final NotificationRepository inbox;
    private final EntityManager em;
    private static final String COLUMNS = "(user_id,actor_id,type,title,message,is_read,created_at,read_at,challenge_id,trade_id,publication_id,event_key)";
    public NotificationService(NotificationRepository inbox,EntityManager em) { this.inbox=inbox; this.em=em; }

    @Transactional(readOnly=true)
    public NotificationResponse.InboxPage list(int uid,int page,int size,boolean unreadOnly) {
        if(page<0 || size<1 || size>100 || (long)page*size>Integer.MAX_VALUE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Paginazione non valida");
        var request=PageRequest.of(page,size);
        var result=unreadOnly?inbox.findByUserIdAndReadFalseOrderByCreatedAtDescIdDesc(uid,request):inbox.findByUserIdOrderByCreatedAtDescIdDesc(uid,request);
        return new NotificationResponse.InboxPage(result.map(NotificationResponse::from).getContent(),page,size,result.getTotalElements(),result.getTotalPages());
    }
    @Transactional(readOnly=true)
    public NotificationResponse.UnreadCount unreadCount(int uid) { return new NotificationResponse.UnreadCount(inbox.countByUserIdAndReadFalse(uid)); }
    @Transactional
    public void setRead(int uid,long id,boolean read) {
        if(inbox.setRead(uid,id,read)==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Notifica non trovata");
    }
    @Transactional
    public NotificationResponse.ReadAllResult readAll(int uid) { return new NotificationResponse.ReadAllResult(inbox.readAll(uid)); }

    /** Append once per challenge event and recipient. Caller owns the gameplay transaction. */
    @Transactional(propagation=Propagation.MANDATORY)
    public void challenge(NotificationType type,Integer recipient,Integer actor,Long id) {
        if(id==null || !(type.name().startsWith("CHALLENGE_") || type==NotificationType.BATTLE_COMPLETED))throw new IllegalArgumentException("Invalid challenge event");
        append(type,recipient,actor,id,null);
    }
    /** Append once per trade event and recipient. Caller owns the gameplay transaction. */
    @Transactional(propagation=Propagation.MANDATORY)
    public void trade(NotificationType type,Integer recipient,Integer actor,Long id) {
        if(id==null || !type.name().startsWith("TRADE_"))throw new IllegalArgumentException("Invalid trade event");
        append(type,recipient,actor,null,id);
    }
    private void append(NotificationType type,Integer recipient,Integer actor,Long challengeId,Long tradeId) {
        if(recipient==null)return; // A surviving participant may remain after account erasure.
        em.flush();
        em.createNativeQuery("INSERT INTO notifications "+COLUMNS+" " + """
            SELECT u.id, (SELECT a.id FROM users a WHERE a.id=CAST(:actor AS integer) AND a.deleted_at IS NULL),
                :type,:title,:message,false,statement_timestamp(),NULL,CAST(:challenge AS bigint),CAST(:trade AS bigint),NULL,:event
            FROM users u WHERE u.id=:uid AND u.deleted_at IS NULL
            ON CONFLICT (user_id,event_key) DO NOTHING
            """).setParameter("actor",actor).setParameter("type",type.name()).setParameter("title",type.title())
            .setParameter("message",type.message()).setParameter("challenge",challengeId).setParameter("trade",tradeId)
            .setParameter("event",type.name()+":"+(challengeId!=null?challengeId:tradeId)).setParameter("uid",recipient).executeUpdate();
    }
    /** Publish immediately visible announcements in the same transaction as the staff operation. */
    @Transactional(propagation=Propagation.MANDATORY)
    public void publishAnnouncement(int id) { publish(id); }
    /** Reconcile currently public scheduled announcements; durable keys prevent repeats after restart. */
    @Transactional
    public void publishAnnouncements() { publish(null); }
    private void publish(Integer id) {
        em.flush();
        var type=NotificationType.ANNOUNCEMENT_PUBLISHED;
        String sql="INSERT INTO notifications "+COLUMNS+" "+"""
            SELECT u.id,NULL,:type,:title,:message,false,GREATEST(p.created_at,COALESCE(p.publish_at,p.created_at)),NULL,NULL,NULL,p.id,
                concat(:type,':',p.id)
            FROM static_pages p JOIN users u ON u.created_at <= GREATEST(p.created_at,COALESCE(p.publish_at,p.created_at))
            WHERE p.slug LIKE 'annuncio-%' AND (p.publish_at IS NULL OR p.publish_at <= statement_timestamp())
                AND (p.expire_at IS NULL OR p.expire_at > statement_timestamp())
                AND u.deleted_at IS NULL AND NOT COALESCE(u.staff_setup_required,false)
                AND NOT EXISTS (SELECT 1 FROM notifications n WHERE n.user_id=u.id AND n.event_key=concat(:type,':',p.id))
            """+(id==null?"":" AND p.id=:publication ")+" ORDER BY u.id,p.id ON CONFLICT (user_id,event_key) DO NOTHING";
        var query=em.createNativeQuery(sql).setParameter("type",type.name()).setParameter("title",type.title()).setParameter("message",type.message());
        if(id!=null)query.setParameter("publication",id);
        query.executeUpdate();
    }
    /** One notice per effective maintenance scheduling operation, not per polling request. */
    @Transactional(propagation=Propagation.MANDATORY)
    public void maintenanceScheduled(Instant from,Instant to) {
        em.flush();
        var type=NotificationType.MAINTENANCE_SCHEDULED;
        var fmt=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("Europe/Rome"));
        String message="Manutenzione prevista dal "+fmt.format(from)+" al "+fmt.format(to)+" (ora italiana).";
        em.createNativeQuery("INSERT INTO notifications "+COLUMNS+" "+"""
            SELECT u.id,NULL,:type,:title,:message,false,statement_timestamp(),NULL,NULL,NULL,NULL,:event
            FROM users u WHERE u.deleted_at IS NULL AND NOT COALESCE(u.staff_setup_required,false)
            ORDER BY u.id ON CONFLICT (user_id,event_key) DO NOTHING
            """).setParameter("type",type.name()).setParameter("title",type.title()).setParameter("message",message)
            .setParameter("event",type.name()+":"+UUID.randomUUID()).executeUpdate();
    }
}
