package com.wrinklewars.dto;
import com.wrinklewars.entities.UserAccount;
/**
 * Authentication response exposing account information needed by the client.
 */
public record AuthResponse(Integer id,String email,String displayName,
    String name,String surname,int credits,int streak,boolean active,java.time.Instant avatarUpdatedAt,Integer roleId,boolean staffSetupRequired) {
    public static AuthResponse from(UserAccount u) {
        return new AuthResponse(u.getId(),u.getEmail(),u.getUsername(),u.getName(),u.getSurname(),
            u.getCreditBalance(),u.getDailyStreak(),u.isActive(),u.getAvatarUpdatedAt(),u.getRoleId(),u.isStaffSetupRequired());
    }
}
