package com.wrinklewars.dto;
public record PurchaseResult(Long id,String pack,int price,int credits,String status,String imageUrl,boolean enabled,String displayName) {}
