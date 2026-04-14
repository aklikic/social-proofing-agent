package com.example.socialproofing.domain;

import java.time.Duration;
import java.time.Instant;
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
    List<String> lastViewBatchKeys,
    List<String> lastOrderBatchKeys) {

  public boolean isViewKeyProcessed(String key) {
    return lastViewBatchKeys.contains(key);
  }

  public boolean isOrderKeyProcessed(String key) {
    return lastOrderBatchKeys.contains(key);
  }

  public boolean isAggregationDue(Instant now, Duration agentTriggerInterval) {
    if (lastAggregatedAt == null) {
      return false;
    }
    return Duration.between(lastAggregatedAt, now).compareTo(agentTriggerInterval) >= 0;
  }

  public ProductState withProduct(String name, String category, int stockLevel) {
    return new ProductState(productId, name, category, stockLevel, currentViewCount, previousViewCount, currentOrderCount, previousOrderCount, cachedMessage, lastAggregatedAt, lastViewBatchKeys, lastOrderBatchKeys);
  }

  public ProductState addViews(int count, List<String> batchKeys) {
    return new ProductState(productId, name, category, stockLevel, currentViewCount + count, previousViewCount, currentOrderCount, previousOrderCount, cachedMessage, lastAggregatedAt, batchKeys, lastOrderBatchKeys);
  }

  public ProductState addOrders(int count, List<String> batchKeys) {
    return new ProductState(productId, name, category, stockLevel, currentViewCount, previousViewCount, currentOrderCount + count, previousOrderCount, cachedMessage, lastAggregatedAt, lastViewBatchKeys, batchKeys);
  }

  public ProductState rotateCounters(Instant aggregatedAt) {
    return new ProductState(productId, name, category, stockLevel, 0, currentViewCount, 0, currentOrderCount, cachedMessage, aggregatedAt, lastViewBatchKeys, lastOrderBatchKeys);
  }

  public ProductState withCachedMessage(CachedSocialProof message) {
    return new ProductState(productId, name, category, stockLevel, currentViewCount, previousViewCount, currentOrderCount, previousOrderCount, message, lastAggregatedAt, lastViewBatchKeys, lastOrderBatchKeys);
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

  public static ProductState empty(String productId) {
    return new ProductState(productId, "", "", 0, 0, 0, 0, 0, null, Instant.now(), List.of(), List.of());
  }
}