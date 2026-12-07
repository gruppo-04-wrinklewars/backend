package com.wrinklewars.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Verifies provider selection and actual local HTTP delivery without external email. */
class PasswordResetMailerTest {
    private PasswordResetMailer mailer(String mode,String key,String from,String origin) {
        return new PasswordResetMailer(mode,key,from,origin);
    }
    @Test void resendStillRequiresAllSettings() {
        assertFalse(mailer("resend","","","http://localhost:5173").configured());
        assertFalse(mailer("resend","synthetic","","https://example.org").configured());
        assertFalse(mailer("resend","synthetic","sender@example.org","").configured());
        assertTrue(mailer("resend","synthetic","sender@example.org","https://example.org").configured());
        assertTrue(mailer("resend","synthetic","sender@example.org","http://localhost:5173").configured());
    }
    @Test void localCaptureNeedsNoCredentials() {
        assertTrue(mailer("mailpit","","","http://localhost:5173").configured());
        assertTrue(mailer(" MAILPIT ","","","http://127.0.0.1:5173/").configured());
        assertFalse(mailer("unknown","synthetic","sender@example.org","http://localhost:5173").configured());
    }
    @Test void mailpitRejectsNonLocalAndMalformedOrigins() {
        for (String origin : new String[]{"https://example.org","http://localhost.evil.example","http://localhost:5173/path",
                "http://localhost:5173?x=1","http://localhost:5173#x","http://user@localhost:5173","ftp://localhost","invalid",""})
            assertFalse(mailer("mailpit","","",origin).configured(),origin);
        assertFalse(mailer("resend","synthetic","sender@example.org","http://example.org").configured());
    }
    @Test void mailpitPostsExpectedMessageWithoutAuthorization() throws Exception {
        var received = new AtomicReference<JsonNode>(); var authorization = new AtomicReference<String>();
        var method = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/api/v1/send", exchange -> {
            try {
                method.set(exchange.getRequestMethod()); authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                received.set(new ObjectMapper().readTree(exchange.getRequestBody()));
                exchange.sendResponseHeaders(200,-1);
            } finally { exchange.close(); }
        });
        server.start();
        try {
            var endpoint = URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/api/v1/send");
            String token="A".repeat(43);
            new PasswordResetMailer("mailpit","synthetic-key","ignored@example.org","http://localhost:5173/",endpoint)
                .send(new PasswordResetService.Delivery("player@example.org",token,"Nonna Pia"));
            var body=received.get(); assertNotNull(body); assertEquals("POST",method.get()); assertNull(authorization.get());
            assertEquals("no-reply@wrinklewars.example",body.path("From").path("Email").asText());
            assertEquals("player@example.org",body.path("To").get(0).path("Email").asText());
            assertEquals("Wrinkle Wars - recupero password",body.path("Subject").asText());
            assertTrue(body.path("Text").asText().contains("http://localhost:5173/nuova-password#token="+token));
            String html=body.path("HTML").asText();
            assertTrue(html.contains("<strong>Nonna Pia</strong>"));
            String link="http://localhost:5173/nuova-password#token="+token;
            assertEquals(2,html.split(java.util.regex.Pattern.quote("href=\""+link+"\""),-1).length-1);
            assertTrue(html.contains("<strong>15 minuti</strong>"));
            assertTrue(html.contains("Reimposta Password"));
            assertFalse(html.contains("{{"));
            assertFalse(body.toString().contains("synthetic-key"));
        } finally { server.stop(0); }
    }
    @Test void resendUsesSameTemplateAndPlainTextWithoutCallingProvider() throws Exception {
        String token="B".repeat(43);
        var delivery=new PasswordResetService.Delivery("player@example.org",token,"Nonna Pia");
        var body=mailer("resend","synthetic","sender@example.org","https://game.example.org").payload(delivery);
        String link="https://game.example.org/nuova-password#token="+token;
        assertEquals("sender@example.org",body.get("from"));
        assertEquals(java.util.List.of("player@example.org"),body.get("to"));
        assertTrue(((String)body.get("text")).contains(link));
        assertTrue(((String)body.get("html")).contains("href=\""+link+"\""));
        assertTrue(((String)body.get("html")).contains("<strong>Nonna Pia</strong>"));
        assertFalse(body.toString().contains("synthetic"));
    }
    @Test void escapesNicknameWithoutExpandingInjectedTemplateFields() throws Exception {
        String nickname="<img src=x onerror=alert(1)> & {{resetUrl}} $5";
        var delivery=new PasswordResetService.Delivery("player@example.org","C".repeat(43),nickname);
        String html=(String)mailer("mailpit","","","http://localhost:5173").payload(delivery).get("HTML");
        assertTrue(html.contains("&lt;img src=x onerror=alert(1)&gt; &amp; {{resetUrl}} $5"));
        assertFalse(html.contains("<img src=x"));
        assertTrue(html.contains("<strong>15 minuti</strong>"));
        assertFalse(delivery.toString().contains(nickname));
        assertFalse(delivery.toString().contains(delivery.token()));
    }
    @Test void disabledProviderDoesNotContactTransport() throws Exception {
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/", exchange->{ calls.incrementAndGet(); exchange.sendResponseHeaders(200,-1); exchange.close(); });
        server.start();
        try {
            new PasswordResetMailer("mailpit","","","https://example.org",URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/"))
                .send(new PasswordResetService.Delivery("player@example.org","A".repeat(43),"Nonna Pia"));
            assertEquals(0,calls.get());
        } finally { server.stop(0); }
    }
}
