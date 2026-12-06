package com.wrinklewars.dto;
import com.wrinklewars.entities.UserAccount;
import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonFormat;
/**
 * Authentication response exposing account information needed by the client.
 */
public record AuthResponse(Integer id,String email,String displayName,
    @Schema(nullable=true) String name,@Schema(nullable=true) String surname,int credits,int streak,boolean active,@Schema(nullable=true) @JsonFormat(shape=JsonFormat.Shape.STRING) java.time.Instant avatarUpdatedAt,Integer roleId,boolean staffSetupRequired) {
    public static AuthResponse from(UserAccount u) {
        return new AuthResponse(u.getId(),u.getEmail(),u.getUsername(),u.getName(),u.getSurname(),
            u.getCreditBalance(),u.getDailyStreak(),u.isActive(),u.getAvatarUpdatedAt(),u.getRoleId(),u.isStaffSetupRequired());
    }
}
