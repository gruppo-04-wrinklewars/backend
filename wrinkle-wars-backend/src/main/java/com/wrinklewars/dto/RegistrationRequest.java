package com.wrinklewars.dto;
import jakarta.validation.constraints.*;
/** Player registration data; privacy information remains separately accessible. */
public record RegistrationRequest(@NotBlank @Email String email,
    @NotBlank @Size(min=2,max=50) String displayName,
    String name,String surname,
    @NotBlank @Size(min=8,max=72) String password) {}
