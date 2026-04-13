package com.example.socialproofing.domain;

public record ProductSignals(
    String productId,
    int viewCount,
    int orderCount,
    TrendDirection trendDirection,
    double trendMultiplier) {
}