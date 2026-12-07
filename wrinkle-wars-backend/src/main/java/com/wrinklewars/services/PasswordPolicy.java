package com.wrinklewars.services;

import java.nio.charset.StandardCharsets;

/** Shared BCrypt input bounds for newly assigned passwords. */
final class PasswordPolicy {
    private PasswordPolicy() {}

    /** Preserves existing Java character minima and enforces the BCrypt UTF-8 byte limit. */
    static boolean valid(String password, int minimum) {
        return password != null && password.length() >= minimum && password.length() <= 72
            && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
