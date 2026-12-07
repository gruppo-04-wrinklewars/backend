package com.wrinklewars.dto;

import java.util.List;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.ArraySchema;

/**
 * API representation of a shop pack and its contents.
 */
public record PackData(@Schema(description="Dynamic staff-defined code; seeded codes MEMORIES, MEDALS, RELICS, DRAWER are examples",example="MEMORIES") String code,
    int price,@ArraySchema(schema=@Schema(allowableValues={"PORCELAIN","SILVER","GOLD","DIAMOND","Rimedi della nonna","Imprevisti","Cimeli di famiglia"})) List<String> rarities,
    @Schema(description="Pack model identifier") Integer id,@Schema(nullable=true,description="Relative /api/images/packs/{id}, or null when no stored image exists") String imageUrl,@Schema(nullable=true) String description,boolean enabled,@Schema(nullable=true) String displayName,
    @Schema(description="Composition aggregated by existing rarity/category name, from database quotas") List<PackContent> content) {
    public record PackContent(@Schema(allowableValues={"PORCELAIN","SILVER","GOLD","DIAMOND","Rimedi della nonna","Imprevisti","Cimeli di famiglia"}) String kind,@Schema(minimum="1") int count) {}
}
