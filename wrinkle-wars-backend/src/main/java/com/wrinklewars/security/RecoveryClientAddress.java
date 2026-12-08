package com.wrinklewars.security;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collections;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Resolves the rate-limit key for password recovery, trusting one explicitly configured proxy only. */
@Component
public class RecoveryClientAddress {
    public static final String HEADER = "X-WW-Client-IP";
    private final String trustedProxy;

    /** An empty proxy setting disables header trust. Hostnames, CIDRs and invalid literals are rejected. */
    public RecoveryClientAddress(@Value("${ww.reset.trusted-proxy:}") String configuredProxy) {
        trustedProxy = configuredProxy.isBlank() ? null : literal(configuredProxy);
        if (!configuredProxy.isBlank() && trustedProxy == null)
            throw new IllegalArgumentException("ww.reset.trusted-proxy must be a single numeric IP address");
    }

    /** The trusted proxy must overwrite the private header with its actual immediate client address. */
    public String resolve(HttpServletRequest request) {
        String peer = literal(request.getRemoteAddr());
        if (peer == null) throw invalidAddress();
        if (!peer.equals(trustedProxy)) return peer;
        var values = Collections.list(request.getHeaders(HEADER));
        if (values.size() != 1) throw invalidAddress();
        String client = literal(values.getFirst());
        if (client == null) throw invalidAddress();
        return client;
    }

    private static ResponseStatusException invalidAddress() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indirizzo client non valido");
    }

    /** Canonicalize numeric literals without resolving hostnames or accepting lists, ports or scopes. */
    private static String literal(String value) {
        if (value == null || value.length() > 45 || value.isEmpty()) return null;
        if (value.indexOf(':') >= 0) {
            if (!value.matches("[0-9a-fA-F:.]+")) return null;
        } else {
            if (!value.matches("(?:0|[1-9][0-9]{0,2})(?:\\.(?:0|[1-9][0-9]{0,2})){3}")) return null;
            for (String part : value.split("\\.")) if (Integer.parseInt(part) > 255) return null;
        }
        try { return InetAddress.getByName(value).getHostAddress(); }
        catch (UnknownHostException ex) { return null; }
    }
}
