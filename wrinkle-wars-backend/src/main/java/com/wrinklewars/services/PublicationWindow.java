package com.wrinklewars.services;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
/**
 * Parses and validates publication timestamps and determines whether content is scheduled, published or expired.
 */
public final class PublicationWindow {
    private PublicationWindow() {}
    /**
     * Parses an ISO-8601 instant, treating missing or blank input as absent and rejecting invalid values.
     *
     * @param value timestamp value from a request
     * @return parsed instant or null for missing or blank input
     * @throws ResponseStatusException for a malformed timestamp
     */
    public static Instant parse(Object value) {
        if(value==null || value instanceof String s && s.isBlank())return null;
        if(value instanceof String s)try{return Instant.parse(s);}catch(java.time.format.DateTimeParseException ignored){}
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Data ISO-8601 non valida");
    }
    /**
     * Rejects an expiry that does not follow the explicit or fallback start instant.
     *
     * @param start optional explicit publication start
     * @param end optional expiry time
     * @param fallback effective start when no explicit start is supplied
     * @throws ResponseStatusException if the expiry is not after the effective start
     */
    public static void validate(Instant start,Instant end,Instant fallback) {
        if(end!=null&&!end.isAfter(start==null?fallback:start))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"La scadenza deve essere successiva all'inizio");
    }
    /**
     * Computes the publication state from the start, expiry and current instant.
     *
     * @param start optional inclusive start
     * @param end optional exclusive expiry
     * @param now instant to evaluate
     * @return the existing Italian publication state used by the API
     */
    public static String status(Instant start,Instant end,Instant now){
        if(end!=null&&!now.isBefore(end))return "SCADUTO";
        return start!=null&&now.isBefore(start)?"PROGRAMMATO":"PUBBLICATO";
    }
    /**
     * Reports whether the publication is currently available to readers.
     */
    public static boolean visible(Instant start,Instant end,Instant now){return "PUBBLICATO".equals(status(start,end,now));}
}
