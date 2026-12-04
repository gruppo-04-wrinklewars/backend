package com.wrinklewars.dto;
/**
 * API response describing a pack purchase.
 */
public record PurchaseResult(Long id,String pack,int price,int credits,String status,String imageUrl,boolean enabled,String displayName) {}
