package com.wrinklewars.controllers;
import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.SupportMessageRepository;
import com.wrinklewars.security.SessionIdentityService;
import jakarta.servlet.http.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;

/**
 * Handles player support requests and their replies.
 */
@RestController @RequestMapping("/api/support/messages")
public class SupportController {
    private final SessionIdentityService identity;
    private final SupportMessageRepository messages;
    private final com.wrinklewars.repositories.TicketReplyRepository replies;
    public SupportController(SessionIdentityService i,SupportMessageRepository m,
        com.wrinklewars.repositories.TicketReplyRepository r){identity=i;messages=m;replies=r;}
    @PostMapping public Map<String,Object> send(@RequestBody Map<String,String> body,HttpServletRequest req){
        UserAccount user=null;
        HttpSession session=req.getSession(false);
        if(session!=null&&session.getAttribute(SessionIdentityService.KEY)!=null)user=identity.require(req);
        String type=safe(body.get("type"),16).toUpperCase(Locale.ROOT);
        if(!Set.of("CONTACT","SUPPORT").contains(type))throw bad("Tipo messaggio non valido");
        String name=safe(user!=null?user.getUsername():body.get("name"),100);
        String email=safe(user!=null?user.getEmail():body.get("email"),254).toLowerCase(Locale.ROOT);
        String subject=safe(body.get("subject"),130);
        String message=safe(body.get("message"),4000);
        if(name.length()<2||!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")||subject.length()<4||message.length()<10)
            throw bad("Compila tutti i campi correttamente (messaggio minimo 10 caratteri)");
        if(messages.countByEmailIgnoreCaseAndCreatedAtAfter(email,Instant.now().minus(Duration.ofHours(1)))>=5)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Troppe richieste: riprova tra un'ora");
        SupportMessage saved=messages.save(new SupportMessage(user==null?null:user.getId(),type,name,email,subject,message));
        return Map.of("ticketId",saved.getId(),"status",saved.getStatus(),"createdAt",saved.getCreatedAt());
    }
    @GetMapping public List<Map<String,Object>> mine(HttpServletRequest req){
        int id=identity.require(req).getId();
        return messages.findByUserIdOrderByCreatedAtDesc(id).stream().map(m -> Map.<String,Object>of(
            "id",m.getId(),"type",m.getType(),"subject",m.getSubject(),"message",m.getMessage(),
            "status",m.getStatus(),"createdAt",m.getCreatedAt())).toList();
    }
    @GetMapping("/{id}/replies")
    public List<Map<String,Object>> replies(@PathVariable Long id,HttpServletRequest req){
        int uid=identity.require(req).getId();
        SupportMessage m=messages.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Ticket sconosciuto"));
        if(!java.util.Objects.equals(m.getUserId(),uid))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Ticket di un altro utente");
        return replies.findByTicketIdOrderByCreatedAtAsc(id).stream().map(r->Map.<String,Object>of(
            "id",r.getId(),"text",r.getText(),"createdAt",r.getCreatedAt(),"authorId",r.getAuthorId())).toList();
    }
    private String safe(String value,int max){
        if(value==null)return "";
        String clean=value.strip();if(clean.length()>max)throw bad("Campo troppo lungo (max "+max+")");return clean;
    }
    private ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
