package com.wrinklewars.dto;
import io.swagger.v3.oas.annotations.media.Schema;
/** The identifier references the global catalog, including consumables. */
public record CardData(Integer id,String name,@Schema(nullable=true) String nickname,@Schema(allowableValues={"ELDER","CONSUMABLE"}) String type,
    @Schema(nullable=true,allowableValues={"WISE","GRUMBLERS","NOSTALGIC","FORGETFUL"}) String faction,
    @Schema(nullable=true,allowableValues={"PORCELAIN","SILVER","GOLD","DIAMOND"}) String rarity,
    @Schema(nullable=true) Integer atk,@Schema(nullable=true) Integer hp,@Schema(nullable=true) Integer weight,
    @Schema(nullable=true) String note,@Schema(nullable=true) String effect,
    @Schema(nullable=true,allowableValues={"Rimedi della nonna","Imprevisti","Cimeli di famiglia"}) String category,
    @Schema(nullable=true,description="Relative /api/images/cards/{id}, or null when no stored image exists") String imageUrl,boolean active,@Schema(nullable=true) String description,
    @Schema(description="Model is an active elder eligible for BASE deck selection; does not imply ownership") boolean availableForDeck) {}
