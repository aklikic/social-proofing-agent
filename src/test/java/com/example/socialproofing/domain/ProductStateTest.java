package com.example.socialproofing.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class ProductStateTest {

  @Test
  void shouldAccumulateViewCount() {
    var state = ProductState.empty("p1")
        .addViews(30, "k1")
        .addViews(17, "k2");

    assertThat(state.currentViewCount()).isEqualTo(47);
  }

  @Test
  void shouldAccumulateOrderCount() {
    var state = ProductState.empty("p1")
        .addOrder("o1")
        .addOrder("o2")
        .addOrder("o3");

    assertThat(state.currentOrderCount()).isEqualTo(3);
  }

  @Test
  void shouldRotateCountersOnAggregation() {
    var now = Instant.now();
    var state = ProductState.empty("p1")
        .addViews(50, "k1")
        .addOrder("o1")
        .addOrder("o2")
        .rotateCounters(now);

    assertThat(state.currentViewCount()).isEqualTo(0);
    assertThat(state.previousViewCount()).isEqualTo(50);
    assertThat(state.currentOrderCount()).isEqualTo(0);
    assertThat(state.previousOrderCount()).isEqualTo(2);
    assertThat(state.lastAggregatedAt()).isEqualTo(now);
  }

  @Test
  void shouldCalculateTrendDirectionUp() {
    var state = ProductState.empty("p1")
        .addViews(10, "k1")
        .rotateCounters(Instant.now())
        .addViews(50, "k2");

    assertThat(state.trendDirection()).isEqualTo(TrendDirection.UP);
    assertThat(state.trendMultiplier()).isEqualTo(5.0);
  }

  @Test
  void shouldCalculateTrendDirectionDown() {
    var state = ProductState.empty("p1")
        .addViews(50, "k1")
        .rotateCounters(Instant.now())
        .addViews(10, "k2");

    assertThat(state.trendDirection()).isEqualTo(TrendDirection.DOWN);
  }

  @Test
  void shouldCalculateTrendDirectionStable() {
    var state = ProductState.empty("p1")
        .addViews(20, "k1")
        .rotateCounters(Instant.now())
        .addViews(20, "k2");

    assertThat(state.trendDirection()).isEqualTo(TrendDirection.STABLE);
  }

  @Test
  void shouldHandleZeroPreviousInTrendMultiplier() {
    var state = ProductState.empty("p1")
        .addViews(50, "k1");

    assertThat(state.trendMultiplier()).isEqualTo(50.0);
  }

  @Test
  void shouldSuppressWhenBelowThreshold() {
    var state = ProductState.empty("p1")
        .addViews(2, "k1");

    assertThat(state.shouldSuppress(3, 0)).isTrue();
  }

  @Test
  void shouldNotSuppressWhenAboveViewThreshold() {
    var state = ProductState.empty("p1")
        .addViews(10, "k1");

    assertThat(state.shouldSuppress(3, 0)).isFalse();
  }

  @Test
  void shouldNotSuppressWhenHasOrders() {
    var state = ProductState.empty("p1")
        .addViews(1, "k1")
        .addOrder("o1");

    assertThat(state.shouldSuppress(3, 0)).isFalse();
  }

  @Test
  void shouldUpdateProductDetails() {
    var state = ProductState.empty("p1")
        .withProduct("PlayStation 6", "Electronics & Tech", 3);

    assertThat(state.name()).isEqualTo("PlayStation 6");
    assertThat(state.category()).isEqualTo("Electronics & Tech");
    assertThat(state.stockLevel()).isEqualTo(3);
  }

  @Test
  void shouldProduceSignals() {
    var state = ProductState.empty("p1")
        .addViews(47, "k1")
        .addOrder("o1");

    var signals = state.toSignals();
    assertThat(signals.productId()).isEqualTo("p1");
    assertThat(signals.viewCount()).isEqualTo(47);
    assertThat(signals.orderCount()).isEqualTo(1);
    assertThat(signals.trendDirection()).isEqualTo(TrendDirection.UP);
  }

  @Test
  void shouldNotBeAggregationDueImmediatelyAfterInit() {
    var now = Instant.now();
    var state = ProductState.empty("p1")
        .addViews(10, "k1");

    assertThat(state.isAggregationDue(now, Duration.ofSeconds(5))).isFalse();
  }

  @Test
  void shouldDetectAggregationDueAfterBucketPeriod() {
    var now = Instant.now();
    var state = ProductState.empty("p1")
        .addViews(10, "k1");
    // Simulate lastAggregatedAt being 6 seconds ago
    state = new ProductState(state.productId(), state.name(), state.category(), state.stockLevel(),
        state.currentViewCount(), state.previousViewCount(), state.currentOrderCount(), state.previousOrderCount(),
        state.cachedMessage(), now.minusSeconds(6), state.recentViewKeys(), state.recentOrderKeys());

    assertThat(state.isAggregationDue(now, Duration.ofSeconds(5))).isTrue();
  }

  @Test
  void shouldNotBeAggregationDueWithinBucketPeriod() {
    var now = Instant.now();
    var state = ProductState.empty("p1")
        .addViews(10, "k1");
    state = new ProductState(state.productId(), state.name(), state.category(), state.stockLevel(),
        state.currentViewCount(), state.previousViewCount(), state.currentOrderCount(), state.previousOrderCount(),
        state.cachedMessage(), now.minusSeconds(2), state.recentViewKeys(), state.recentOrderKeys());

    assertThat(state.isAggregationDue(now, Duration.ofSeconds(5))).isFalse();
  }

  @Test
  void shouldDetectAlreadyProcessedViewKey() {
    var state = ProductState.empty("p1")
        .addViews(10, "vk-1");

    assertThat(state.isViewKeyProcessed("vk-1")).isTrue();
    assertThat(state.isViewKeyProcessed("vk-2")).isFalse();
    assertThat(state.isOrderKeyProcessed("vk-1")).isFalse();
  }

  @Test
  void shouldDetectAlreadyProcessedOrderKey() {
    var state = ProductState.empty("p1")
        .addOrder("ok-1");

    assertThat(state.isOrderKeyProcessed("ok-1")).isTrue();
    assertThat(state.isOrderKeyProcessed("ok-2")).isFalse();
    assertThat(state.isViewKeyProcessed("ok-1")).isFalse();
  }

  @Test
  void shouldKeepOnlyLast10Keys() {
    var state = ProductState.empty("p1");
    for (int i = 0; i < 15; i++) {
      state = state.addViews(1, "vk-" + i);
    }

    assertThat(state.recentViewKeys()).hasSize(10);
    assertThat(state.isViewKeyProcessed("vk-0")).isFalse();
    assertThat(state.isViewKeyProcessed("vk-14")).isTrue();
  }
}