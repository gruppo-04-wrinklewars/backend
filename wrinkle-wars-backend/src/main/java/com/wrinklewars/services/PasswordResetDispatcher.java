package com.wrinklewars.services;

import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Queues recovery requests independently of account existence and bounds provider load. */
@Component
public class PasswordResetDispatcher {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetDispatcher.class);
    private record Window(Instant expires, int count) {}
    private final Map<String, Window> windows = new HashMap<>();
    private final PasswordResetService resets;
    private final PasswordResetMailer mailer;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(64), task -> { Thread t = new Thread(task, "password-reset-email"); t.setDaemon(true); return t; });
    public PasswordResetDispatcher(PasswordResetService resets, PasswordResetMailer mailer) {
        this.resets = resets; this.mailer = mailer;
    }
    public void request(String email, String remoteAddress) {
        if (!mailer.configured()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Recupero password temporaneamente non disponibile");
        limit("request:" + remoteAddress, 5);
        try {
            // Always queue valid requests, including unknown addresses. Email is sent after the issue transaction commits.
            worker.execute(() -> {
                try { resets.issue(email).ifPresent(mailer::send); }
                catch (RuntimeException ex) { log.warn("Password reset request failed"); }
            });
        } catch (RejectedExecutionException ex) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Riprova tra qualche minuto");
        }
    }
    public void limitReset(String remoteAddress) { limit("reset:" + remoteAddress, 20); }
    private synchronized void limit(String key, int maximum) {
        Instant now = Instant.now();
        windows.entrySet().removeIf(e -> !now.isBefore(e.getValue().expires()));
        Window current = windows.get(key);
        if (current == null && windows.size() >= 4096 || current != null && current.count() >= maximum)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Riprova tra qualche minuto");
        windows.put(key, current == null ? new Window(now.plusSeconds(600), 1) : new Window(current.expires(), current.count() + 1));
    }
    @PreDestroy public void shutdown() { worker.shutdownNow(); }
}
