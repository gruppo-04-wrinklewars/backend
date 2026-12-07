package com.wrinklewars.dto;
import io.swagger.v3.oas.annotations.media.Schema;
/**
 * API response describing a pack purchase.
 */
public record PurchaseResult(@Schema(description="Purchased pack instance identifier; use for opening") Long id,@Schema(description="Dynamic pack model code",example="MEMORIES") String pack,int price,int credits,
    @Schema(allowableValues={"UNOPENED","OPENED"}) String status,@Schema(nullable=true,description="Relative /api/images/packs/{packId}, or null when no stored image exists") String imageUrl,boolean enabled,@Schema(nullable=true) String displayName,@Schema(description="Pack model ID, distinct from purchase id") Integer packId) {}
