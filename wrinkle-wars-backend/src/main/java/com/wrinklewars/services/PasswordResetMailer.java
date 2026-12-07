package com.wrinklewars.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Delivers recovery mail to a local capture inbox or the optional HTTPS provider. */
@Component
public class PasswordResetMailer {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailer.class);
    private static final URI RESEND = URI.create("https://api.resend.com/emails");
    private static final URI MAILPIT = URI.create("http://mailpit:8025/api/v1/send");
    private final String provider, key, sender, frontend;
    private final URI mailpitEndpoint;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json = new ObjectMapper();

    @Autowired
    public PasswordResetMailer(@Value("${WW_RESET_EMAIL_PROVIDER:resend}") String provider,
            @Value("${WW_RESET_EMAIL_API_KEY:}") String key,
            @Value("${WW_RESET_EMAIL_FROM:}") String sender,
            @Value("${WW_RESET_FRONTEND_ORIGIN:}") String frontend) {
        this(provider, key, sender, frontend, MAILPIT);
    }

    // Package-private transport seam for loopback-only unit tests; not an external setting.
    PasswordResetMailer(String provider, String key, String sender, String frontend, URI mailpitEndpoint) {
        this.provider = provider.strip().toLowerCase(Locale.ROOT);
        this.key = key.strip(); this.sender = sender.strip(); this.frontend = frontend.strip().replaceAll("/+$", "");
        this.mailpitEndpoint = mailpitEndpoint;
    }

    public boolean configured() {
        if (frontend.isBlank()) return false;
        try {
            URI uri = URI.create(frontend);
            boolean local = "localhost".equalsIgnoreCase(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
            boolean http = "http".equalsIgnoreCase(uri.getScheme()), https = "https".equalsIgnoreCase(uri.getScheme());
            if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || (uri.getPath() != null && !uri.getPath().isEmpty())) return false;
            return switch (provider) {
                case "mailpit" -> local && (http || https);
                case "resend" -> !key.isBlank() && !sender.isBlank() && (https || (local && http));
                default -> false;
            };
        } catch (IllegalArgumentException ex) { return false; }
    }

    private static final Pattern TEMPLATE_FIELD = Pattern.compile("\\{\\{(nickname|resetUrl|expirationMinutes)\\}\\}");

    /** Renders the supplied classpath template once; account text is never interpreted as markup or a template field. */
    private static String html(PasswordResetService.Delivery delivery, String link) throws IOException {
        try (var stream = PasswordResetMailer.class.getResourceAsStream("/templates/password-reset.html")) {
            if (stream == null) throw new IOException("Password reset template missing");
            String template = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> fields = Map.of(
                "nickname", HtmlUtils.htmlEscape(delivery.nickname(), "UTF-8"),
                "resetUrl", HtmlUtils.htmlEscape(link, "UTF-8"),
                "expirationMinutes", Long.toString(PasswordResetService.TOKEN_TTL_MINUTES));
            return TEMPLATE_FIELD.matcher(template).replaceAll(match -> Matcher.quoteReplacement(fields.get(match.group(1))));
        }
    }

    // Shared production payload, also inspected by offline provider-contract tests.
    Map<String, Object> payload(PasswordResetService.Delivery delivery) throws IOException {
        String link = frontend + "/nuova-password#token=" + delivery.token();
        String subject = "Wrinkle Wars - recupero password";
        String message = "Ciao, " + delivery.nickname() + "!\n\nPer reimpostare la password, apri questo link entro "
            + PasswordResetService.TOKEN_TTL_MINUTES + " minuti: " + link
            + "\nIl link può essere utilizzato una sola volta. Se non hai richiesto il recupero, ignora questa email.";
        String rendered = html(delivery, link);
        return provider.equals("mailpit")
            ? Map.of("From", Map.of("Name", "Wrinkle Wars", "Email", "no-reply@wrinklewars.example"),
                "To", List.of(Map.of("Email", delivery.email())), "Subject", subject, "Text", message, "HTML", rendered)
            : Map.of("from", sender, "to", List.of(delivery.email()), "subject", subject, "text", message, "html", rendered);
    }

    public void send(PasswordResetService.Delivery delivery) {
        if (!configured()) return;
        try {
            boolean local = provider.equals("mailpit");
            Map<String, Object> payload = payload(delivery);
            HttpRequest.Builder request = HttpRequest.newBuilder(local ? mailpitEndpoint : RESEND)
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json");
            if (!local) request.header("Authorization", "Bearer " + key);
            int status = client.send(request.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build(),
                HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status < 200 || status >= 300) log.warn("Password reset email provider returned HTTP {}", status);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            // Never log provider payloads, tokens or credentials.
            log.warn("Password reset email delivery failed");
        }
    }
}
