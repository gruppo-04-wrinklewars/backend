package com.wrinklewars.services;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountService {
    private final EntityManager em;
    private final UserAccountRepository users;
    public AccountService(EntityManager em,UserAccountRepository users) {
        this.em=em;this.users=users;
    }
    @Transactional
    public UserAccount profile(UserAccount user,String name,String surname,String nickname,String mail) {
        if(nickname!=null) {
            String n=nickname.trim();
            if(n.length()<2||n.length()>50)throw bad("Nickname non valido");
            if(users.findByUsernameIgnoreCase(n).filter(x->!x.getId().equals(user.getId())).isPresent())throw bad("Nickname già utilizzato");
            user.setUsername(n);
        }
        if(mail!=null) {
            String email=mail.trim().toLowerCase(Locale.ROOT);
            if(!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))throw bad("Email non valida");
            if(users.findByEmailIgnoreCase(email).filter(x->!x.getId().equals(user.getId())).isPresent())throw bad("Email già utilizzata");
            user.setEmail(email);
        }
        if(name!=null){if(name.length()>80)throw bad("Nome troppo lungo");user.setName(name.trim());}
        if(surname!=null){if(surname.length()>80)throw bad("Cognome troppo lungo");user.setSurname(surname.trim());}
        user.setUpdatedAt(Instant.now());return users.save(user);
    }
    private static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
