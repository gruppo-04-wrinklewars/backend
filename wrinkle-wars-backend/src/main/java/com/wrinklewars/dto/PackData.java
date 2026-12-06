package com.wrinklewars.dto;

import java.util.List;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.ArraySchema;

/**
 * API representation of a shop pack and its contents.
 */
public record PackData(@Schema(description="Dynamic staff-defined code; seeded codes MEMORIES, MEDALS, RELICS, DRAWER are examples",example="MEMORIES") String code,
    int price,@ArraySchema(schema=@Schema(allowableValues={"PORCELAIN","SILVER","GOLD","DIAMOND","Rimedi della nonna","Imprevisti","Cimeli di famiglia"})) List<String> rarities,
    Integer id,@Schema(nullable=true) String imageUrl,@Schema(nullable=true) String description,boolean enabled,@Schema(nullable=true) String displayName) {}
