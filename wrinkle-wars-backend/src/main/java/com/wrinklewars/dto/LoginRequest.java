package com.wrinklewars.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** Validated password login; omitted or null rememberMe means false. */
public record LoginRequest(@NotBlank @jakarta.validation.constraints.Email String email,@NotBlank String password,
    @Schema(type="boolean",defaultValue="false",description="Remember this player device for at most 30 days; ignored for staff") boolean rememberMe) {
    @JsonCreator(mode=JsonCreator.Mode.PROPERTIES)
    public static LoginRequest read(@JsonProperty("email") String email,@JsonProperty("password") String password,
        @JsonProperty("rememberMe") Object rememberMe) {
        if(rememberMe!=null&&!(rememberMe instanceof Boolean))throw new IllegalArgumentException("rememberMe must be boolean");
        return new LoginRequest(email,password,Boolean.TRUE.equals(rememberMe));
    }
}
