package com.wrinklewars.dto;
import io.swagger.v3.oas.annotations.media.Schema;
/**
 * API response describing a pack purchase.
 */
public record PurchaseResult(Long id,@Schema(description="Dynamic pack model code",example="MEMORIES") String pack,int price,int credits,
    @Schema(allowableValues={"UNOPENED","OPENED"}) String status,@Schema(nullable=true) String imageUrl,boolean enabled,@Schema(nullable=true) String displayName) {}
