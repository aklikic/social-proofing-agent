package com.example.socialproofing.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public record ProductState(
    String productId,
    String name,
    String category,
    int stockLevel,
    int currentViewCount,
    int previousViewCount,
    int currentOrderCount,
    int previousOrderCount,
    CachedSocialProof cachedMessage,
    Instant lastAggregatedAt,
    List<String> recentViewKeys,
    List<String> recentOrderKeys) {

  private static final int MAX_RECENT_KEYS = 10;

  public boolean isViewKeyProcessed(String key) {
    return recentViewKeys.contains(key);
  }

  public boolean isOrderKeyProcessed(String key) {
    return recentOrderKeys.contains(key);
  }

  public boolean isAggregationDue(Instant now, Duration bucketSize) {
    if (lastAggregatedAt == null) {
      return false;
    }
    return Duration.between(lastAggregatedAt, now).compareTo(bucketSize) >= 0;
  }

  public ProductState withProduct(String name, String category, int stockLevel) {
    return new ProductState(productId, name, category, stockLevel, currentViewCount, previousViewCount, currentOrderCount, previousOrderCount, cachedMessage, lastAggregatedAt, recentViewKeys, recentOrderKeys);
  }

  public ProductState addViews(int count, String idempotencyKey) {
    var keys = appendKey(recentViewKeys, idempotencyKey);
    return new ProductState(productId, name, category, stockLevel, currentViewCount + count, previousViewCount, currentOrderCount, previousOrderCount, cachedMessage, lastAggregatedAt, keys, recentOrderKeys);
  }

  public ProductState addOrder(String idempotencyKey) {
    var keys = appendKey(recentOrderKeys, idempotencyKey);
    return new ProductState(productId, name, category, stockLevel, currentViewCount, previousViewCount, currentOrderCount + 1, previousOrderCount, cachedMessage, lastAggregatedAt, recentViewKeys, keys);
  }

  public ProductState rotateCounters(Instant aggregatedAt) {
    return new ProductState(productId, name, category, stockLevel, 0, currentViewCount, 0, currentOrderCount, cachedMessage, aggregatedAt, recentViewKeys, recentOrderKeys);
  }

  public ProductState withCachedMessage(CachedSocialProof message) {
    return new ProductState(productId, name, category, stockLevel, currentViewCount, previousViewCount, currentOrderCount, previousOrderCount, message, lastAggregatedAt, recentViewKeys, recentOrderKeys);
  }

  public TrendDirection trendDirection() {
    if (currentViewCount > previousViewCount) return TrendDirection.UP;
    if (currentViewCount < previousViewCount) return TrendDirection.DOWN;
    return TrendDirection.STABLE;
  }

  public double trendMultiplier() {
    return currentViewCount / (double) Math.max(previousViewCount, 1);
  }

  public ProductSignals toSignals() {
    return new ProductSignals(
        productId,
        name,
        category,
        stockLevel,
        currentViewCount,
        currentOrderCount,
        trendDirection(),
        trendMultiplier());
  }

  public boolean shouldSuppress(int minViews, int minOrders) {
    return currentViewCount < minViews && currentOrderCount <= minOrders;
  }

  private static List<String> appendKey(List<String> keys, String key) {
    var updated = new ArrayList<>(keys);
    updated.add(key);
    if (updated.size() > MAX_RECENT_KEYS) {
      updated = new ArrayList<>(updated.subList(updated.size() - MAX_RECENT_KEYS, updated.size()));
    }
    return List.copyOf(updated);
  }

  public static ProductState empty(String productId) {
    return new ProductState(productId, "", "", 0, 0, 0, 0, 0, null, Instant.now(), List.of(), List.of());
  }
}