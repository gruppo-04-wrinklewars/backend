package com.wrinklewars.dto;
import jakarta.validation.constraints.*;
/** Player registration data; privacy information remains separately accessible. */
public record RegistrationRequest(@NotBlank @Email @Size(max=254) String email,
    @NotBlank @Size(min=2,max=50) String displayName,
    @Size(max=80) String name,@Size(max=80) String surname,
    @NotBlank @Size(min=8,max=72)
    @io.swagger.v3.oas.annotations.media.Schema(description="At least 8 characters; at most 72 UTF-8 bytes") String password) {}
