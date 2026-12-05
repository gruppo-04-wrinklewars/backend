package com.wrinklewars.services;
import com.wrinklewars.entities.*;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
/**
 * Persists the singleton maintenance window, exposes its current status and serializes administrative changes.
 */
@Service
public class MaintenanceService {
    private final EntityManager em; private final AuditTrailService audit; private final NotificationService notifications;
    public MaintenanceService(EntityManager em,AuditTrailService audit,NotificationService notifications){this.em=em;this.audit=audit;this.notifications=notifications;}
    /**
     * Tests whether the current instant is inside the maintenance interval, including its start and excluding its end.
     *
     * @param from inclusive start, or null if no window exists
     * @param to exclusive end, or null if no window exists
     * @param now instant to evaluate
     * @return true only when both bounds exist and the instant is inside the interval
     */
    public static boolean active(Instant from,Instant to,Instant now){return from!=null&&to!=null&&!now.isBefore(from)&&now.isBefore(to);}
    /**
     * Builds the public status from the persisted window and the supplied clock instant.
     */
    private Map<String,Object> snapshot(MaintenanceWindow w,Instant now){
        if(w==null)return Map.of("active",false,"scheduled",false);
        return Map.of("active",active(w.getStartsAt(),w.getEndsAt(),now),"scheduled",now.isBefore(w.getStartsAt()),"startsAt",w.getStartsAt().toString(),"endsAt",w.getEndsAt().toString(),"message",w.getMessage());
    }
    /**
     * Reads the current maintenance status from PostgreSQL without modifying it.
     */
    @Transactional(readOnly=true) public Map<String,Object> status(){return snapshot(em.find(MaintenanceWindow.class,1),Instant.now());}
    /**
     * Locks the BASE configuration row to serialize changes to the singleton window.
     */
    private void lock(){GameModeConfiguration mode=em.createQuery("select m from GameModeConfiguration m where m.name = 'BASE'",GameModeConfiguration.class).getSingleResult();em.lock(mode,LockModeType.PESSIMISTIC_WRITE);}
    /**
     * Validates the interval and message, creates or replaces the singleton window and audits the change.
     *
     * @param actor identifier of the authorized staff member
     * @param data requested startsAt, endsAt and message values
     * @return the resulting public maintenance status
     * @throws ResponseStatusException if the time window or message is invalid
     */
    @Transactional public Map<String,Object> schedule(int actor,Map<String,Object> data){
        if(!Set.of("startsAt","endsAt","message").containsAll(data.keySet()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Campi manutenzione non validi");
        Instant now=Instant.now(),from=PublicationWindow.parse(data.get("startsAt")),to=PublicationWindow.parse(data.get("endsAt"));if(from==null)from=now;
        if(to==null||!to.isAfter(from)||!to.isAfter(now))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Fine manutenzione non valida");
        if(!(data.get("message") instanceof String message)||message.isBlank()||message.strip().length()>500)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Messaggio obbligatorio (max 500 caratteri)");
        lock();MaintenanceWindow w=em.find(MaintenanceWindow.class,1);var before=snapshot(w,now);
        if(w==null){w=new MaintenanceWindow(from,to,message.strip());em.persist(w);}else w.change(from,to,message.strip());
        var after=snapshot(w,now);audit.record(actor,"UPDATE","maintenance_window","1",before,after);
        if(!before.equals(after))notifications.maintenanceScheduled(from,to);return after;
    }
    /**
     * Removes the existing maintenance window and records its previous state in the audit trail.
     *
     * @param actor identifier of the authorized staff member
     */
    @Transactional public void cancel(int actor){lock();MaintenanceWindow w=em.find(MaintenanceWindow.class,1);if(w!=null){var before=snapshot(w,Instant.now());em.remove(w);audit.record(actor,"DELETE","maintenance_window","1",before,Map.of());}}
    /**
     * Rejects blocked operations with HTTP 503 while maintenance is active.
     *
     * @throws ResponseStatusException when the maintenance window is active
     */
    @Transactional(readOnly=true) public void requireAvailable(){var status=status();if(Boolean.TRUE.equals(status.get("active")))throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,String.valueOf(status.get("message")));}
}
