package com.wrinklewars.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Validated request payload for account authentication.
 */
public record LoginRequest(@NotBlank @jakarta.validation.constraints.Email String email, @NotBlank String password) {}
