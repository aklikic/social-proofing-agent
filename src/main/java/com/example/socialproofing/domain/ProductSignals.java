package com.example.socialproofing.domain;

public record ProductSignals(
    String productId,
    String productName,
    String category,
    int stockLevel,
    int viewCount,
    int orderCount,
    TrendDirection trendDirection,
    double trendMultiplier) {
}