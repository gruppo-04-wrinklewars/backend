package com.wrinklewars.dto;

import java.util.List;

public record PackData(String code, int price, List<String> rarities,Integer id,String imageUrl,String description,boolean enabled,String displayName) {}
