package com.wrinklewars.dto;

import java.util.List;

/**
 * API representation of a shop pack and its contents.
 */
public record PackData(String code, int price, List<String> rarities,Integer id,String imageUrl,String description,boolean enabled,String displayName) {}
