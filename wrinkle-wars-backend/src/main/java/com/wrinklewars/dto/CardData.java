package com.wrinklewars.dto;
/** The identifier references the global catalog, including consumables. */
public record CardData(Integer id,String name,String nickname,String type,String faction,
    String rarity,Integer atk,Integer hp,Integer weight,String note,String effect,String category,String imageUrl,boolean active,String description) {}
