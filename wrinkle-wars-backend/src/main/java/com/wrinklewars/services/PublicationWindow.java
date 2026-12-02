package com.wrinklewars.services;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
public final class PublicationWindow {
    private PublicationWindow() {}
    public static Instant parse(Object value) {
        if(value==null || value instanceof String s && s.isBlank())return null;
        if(value instanceof String s)try{return Instant.parse(s);}catch(java.time.format.DateTimeParseException ignored){}
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Data ISO-8601 non valida");
    }
    public static void validate(Instant start,Instant end,Instant fallback) {
        if(end!=null&&!end.isAfter(start==null?fallback:start))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"La scadenza deve essere successiva all'inizio");
    }
    public static String status(Instant start,Instant end,Instant now){
        if(end!=null&&!now.isBefore(end))return "SCADUTO";
        return start!=null&&now.isBefore(start)?"PROGRAMMATO":"PUBBLICATO";
    }
    public static boolean visible(Instant start,Instant end,Instant now){return "PUBBLICATO".equals(status(start,end,now));}
}
