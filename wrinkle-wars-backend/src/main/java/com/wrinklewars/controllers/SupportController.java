package com.wrinklewars.controllers;
import static com.wrinklewars.dto.PlayerApiContracts.*;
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
    @io.swagger.v3.oas.annotations.Operation(summary="Submit a support request",description="CSRF required. A valid remembered player device may restore identity before submission. Authenticated requests use account name and email; anonymous requests require contact fields. Revoked authenticated sessions are rejected.")
    @PostMapping public SupportReceipt send(@RequestBody SupportRequest body,HttpServletRequest req){
        UserAccount user=identity.forSupportSubmission(req);
        String type=safe(body.type(),16).toUpperCase(Locale.ROOT);
        if(!Set.of("CONTACT","SUPPORT").contains(type))throw bad("Tipo messaggio non valido");
        String name=safe(user!=null?user.getUsername():body.name(),100);
        String email=safe(user!=null?user.getEmail():body.email(),254).toLowerCase(Locale.ROOT);
        String subject=safe(body.subject(),130);
        String message=safe(body.message(),4000);
        if(name.length()<2||!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")||subject.length()<4||message.length()<10)
            throw bad("Compila tutti i campi correttamente (messaggio minimo 10 caratteri)");
        if(messages.countByEmailIgnoreCaseAndCreatedAtAfter(email,Instant.now().minus(Duration.ofHours(1)))>=5)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Troppe richieste: riprova tra un'ora");
        SupportMessage saved=messages.save(new SupportMessage(user==null?null:user.getId(),type,name,email,subject,message));
        return new SupportReceipt(saved.getId(),saved.getStatus(),saved.getCreatedAt());
    }
    @GetMapping public List<SupportItem> mine(HttpServletRequest req){
        int id=identity.require(req).getId();
        return messages.findByUserIdOrderByCreatedAtDesc(id).stream().map(m -> new SupportItem(m.getId(),m.getType(),m.getSubject(),m.getMessage(),m.getStatus(),m.getCreatedAt())).toList();
    }
    @GetMapping("/{id}/replies")
    public List<SupportReply> replies(@PathVariable Long id,HttpServletRequest req){
        int uid=identity.require(req).getId();
        SupportMessage m=messages.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Ticket sconosciuto"));
        if(!java.util.Objects.equals(m.getUserId(),uid))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Ticket di un altro utente");
        return replies.findByTicketIdOrderByCreatedAtAsc(id).stream().map(r->new SupportReply(r.getId(),r.getText(),r.getCreatedAt(),r.getAuthorId())).toList();
    }
    private String safe(String value,int max){
        if(value==null)return "";
        String clean=value.strip();if(clean.length()>max)throw bad("Campo troppo lungo (max "+max+")");return clean;
    }
    private ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
