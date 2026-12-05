package com.wrinklewars.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Sends transactional email over HTTPS without exposing credentials or tokens in logs. */
@Component
public class PasswordResetMailer {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailer.class);
    private final String key, sender, frontend;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json = new ObjectMapper();
    public PasswordResetMailer(@Value("${WW_RESET_EMAIL_API_KEY:}") String key,
            @Value("${WW_RESET_EMAIL_FROM:}") String sender,
            @Value("${WW_RESET_FRONTEND_ORIGIN:}") String frontend) {
        this.key = key.strip(); this.sender = sender.strip(); this.frontend = frontend.strip().replaceAll("/+$", "");
    }
    public boolean configured() {
        if (key.isBlank() || sender.isBlank() || frontend.isBlank()) return false;
        try {
            URI uri = URI.create(frontend);
            boolean local = "localhost".equalsIgnoreCase(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
            return uri.getHost() != null && uri.getUserInfo() == null && uri.getQuery() == null
                && uri.getFragment() == null && (uri.getPath() == null || uri.getPath().isEmpty())
                && ("https".equalsIgnoreCase(uri.getScheme()) || (local && "http".equalsIgnoreCase(uri.getScheme())));
        } catch (IllegalArgumentException ex) { return false; }
    }
    public void send(PasswordResetService.Delivery delivery) {
        if (!configured()) return;
        try {
            // A fragment keeps the token out of HTTP request URLs and referrer headers.
            String link = frontend + "/nuova-password#token=" + delivery.token();
            String body = json.writeValueAsString(Map.of("from", sender, "to", List.of(delivery.email()),
                "subject", "Wrinkle Wars - recupero password", "text",
                "Per reimpostare la password, apri questo link entro 15 minuti: " + link
                    + "\nSe non hai richiesto il recupero, ignora questa email."));
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.resend.com/emails"))
                .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
            int status = client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status < 200 || status >= 300) log.warn("Password reset email provider returned HTTP {}", status);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            // Exception messages may contain request payloads or credentials.
            log.warn("Password reset email delivery failed");
        }
    }
}
