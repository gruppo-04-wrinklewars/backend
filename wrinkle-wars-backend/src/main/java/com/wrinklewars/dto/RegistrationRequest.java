package com.wrinklewars.dto;
import jakarta.validation.constraints.*;
/** The server validates legal acknowledgements before creating accounts. */
public record RegistrationRequest(@NotBlank @Email String email,
    @NotBlank @Size(min=2,max=50) String displayName,
    String name,String surname,
    @NotBlank @Size(min=8,max=72) String password,
    @AssertTrue(message="Occorre leggere l'informativa privacy") boolean privacyRead,
    @AssertTrue(message="Occorre prendere visione del trattamento dei dati") boolean dataProcessingAccepted,
    @NotBlank String policyVersion) {}
