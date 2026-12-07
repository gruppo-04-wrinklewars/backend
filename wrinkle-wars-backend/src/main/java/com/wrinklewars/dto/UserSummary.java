package com.wrinklewars.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.wrinklewars.entities.UserAccount;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Compact account representation for player lookup, without avatar bytes. */
public record UserSummary(Integer id,String displayName,
    @Schema(nullable=true) @JsonFormat(shape=JsonFormat.Shape.STRING) Instant avatarUpdatedAt) {
    public static UserSummary from(UserAccount user){return new UserSummary(user.getId(),user.getUsername(),user.getAvatarUpdatedAt());}
}
