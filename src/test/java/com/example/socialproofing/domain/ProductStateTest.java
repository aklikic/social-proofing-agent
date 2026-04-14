package com.example.socialproofing.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProductStateTest {

  @Test
  void shouldAccumulateViewCount() {
    var state = ProductState.empty("p1")
        .addViews(30, List.of("k1"))
        .addViews(17, List.of("k2"));

    assertThat(state.currentViewCount()).isEqualTo(47);
  }

  @Test
  void shouldAccumulateOrderCount() {
    var state = ProductState.empty("p1")
        .addOrders(3, List.of("o1", "o2", "o3"));

    assertThat(state.currentOrderCount()).isEqualTo(3);
  }

  @Test
  void shouldRotateCountersOnAggregation() {
    var now = Instant.now();
    var state = ProductState.empty("p1")
        .addViews(50, List.of("k1"))
        .addOrders(2, List.of("o1", "o2"))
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
        .addViews(10, List.of("k1"))
        .rotateCounters(Instant.now())
        .addViews(50, List.of("k2"));

    assertThat(state.trendDirection()).isEqualTo(TrendDirection.UP);
    assertThat(state.trendMultiplier()).isEqualTo(5.0);
  }

  @Test
  void shouldCalculateTrendDirectionDown() {
    var state = ProductState.empty("p1")
        .addViews(50, List.of("k1"))
        .rotateCounters(Instant.now())
        .addViews(10, List.of("k2"));

    assertThat(state.trendDirection()).isEqualTo(TrendDirection.DOWN);
  }

  @Test
  void shouldCalculateTrendDirectionStable() {
    var state = ProductState.empty("p1")
        .addViews(20, List.of("k1"))
        .rotateCounters(Instant.now())
        .addViews(20, List.of("k2"));

    assertThat(state.trendDirection()).isEqualTo(TrendDirection.STABLE);
  }

  @Test
  void shouldHandleZeroPreviousInTrendMultiplier() {
    var state = ProductState.empty("p1")
        .addViews(50, List.of("k1"));

    assertThat(state.trendMultiplier()).isEqualTo(50.0);
  }

  @Test
  void shouldSuppressWhenBelowThreshold() {
    var state = ProductState.empty("p1")
        .addViews(2, List.of("k1"));

    assertThat(state.shouldSuppress(3, 0)).isTrue();
  }

  @Test
  void shouldNotSuppressWhenAboveViewThreshold() {
    var state = ProductState.empty("p1")
        .addViews(10, List.of("k1"));

    assertThat(state.shouldSuppress(3, 0)).isFalse();
  }

  @Test
  void shouldNotSuppressWhenHasOrders() {
    var state = ProductState.empty("p1")
        .addViews(1, List.of("k1"))
        .addOrders(1, List.of("o1"));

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
        .addViews(47, List.of("k1"))
        .addOrders(1, List.of("o1"));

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
        .addViews(10, List.of("k1"));

    assertThat(state.isAggregationDue(now, Duration.ofSeconds(5))).isFalse();
  }

  @Test
  void shouldDetectAggregationDueAfterInterval() {
    var now = Instant.now();
    var state = new ProductState("p1", "", "", 0, 10, 0, 0, 0, null,
        now.minusSeconds(6), List.of(), List.of());

    assertThat(state.isAggregationDue(now, Duration.ofSeconds(5))).isTrue();
  }

  @Test
  void shouldOverwriteBatchKeysOnAddViews() {
    var state = ProductState.empty("p1")
        .addViews(10, List.of("k1", "k2"))
        .addViews(5, List.of("k3"));

    assertThat(state.lastViewBatchKeys()).containsExactly("k3");
    assertThat(state.isViewKeyProcessed("k1")).isFalse();
    assertThat(state.isViewKeyProcessed("k3")).isTrue();
  }

  @Test
  void shouldOverwriteBatchKeysOnAddOrders() {
    var state = ProductState.empty("p1")
        .addOrders(2, List.of("o1", "o2"))
        .addOrders(1, List.of("o3"));

    assertThat(state.lastOrderBatchKeys()).containsExactly("o3");
    assertThat(state.isOrderKeyProcessed("o1")).isFalse();
    assertThat(state.isOrderKeyProcessed("o3")).isTrue();
  }
}