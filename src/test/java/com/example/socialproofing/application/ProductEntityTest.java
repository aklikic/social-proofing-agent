package com.example.socialproofing.application;

import akka.Done;
import akka.javasdk.testkit.EventSourcedTestKit;
import com.example.socialproofing.domain.*;
import com.typesafe.config.ConfigFactory;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ProductEntityTest {

  private static final com.typesafe.config.Config TEST_CONFIG = ConfigFactory.parseMap(Map.of(
      "social-proofing.bucket-size", "1s"
  ));

  private EventSourcedTestKit<ProductState, ProductEvent, ProductEntity> createTestKit(String entityId) {
    return EventSourcedTestKit.of(entityId, ctx -> new ProductEntity(ctx, TEST_CONFIG));
  }

  @Test
  void shouldUpdateProduct() {
    var testKit = createTestKit("p1");
    var result = testKit.method(ProductEntity::updateProduct)
        .invoke(new ProductEntity.UpdateProduct("PlayStation 6", "Electronics & Tech", 3));

    assertThat(result.isReply()).isTrue();
    assertThat(result.getReply()).isEqualTo(Done.getInstance());
    assertThat(testKit.getState().name()).isEqualTo("PlayStation 6");
  }

  @Test
  void shouldRecordViews() {
    var testKit = createTestKit("p1");
    var result = testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-1", 50));

    assertThat(result.isReply()).isTrue();
    assertThat(result.getReply().viewCount()).isEqualTo(50);
  }

  @Test
  void shouldRejectZeroViews() {
    var testKit = createTestKit("p1");
    var result = testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-1", 0));

    assertThat(result.isError()).isTrue();
  }

  @Test
  void shouldDeduplicateViews() {
    var testKit = createTestKit("p1");
    testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-dup", 50));

    var result = testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-dup", 50));

    assertThat(result.isReply()).isTrue();
    assertThat(result.getReply().viewCount()).isEqualTo(50);
  }

  @Test
  void shouldRecordOrder() {
    var testKit = createTestKit("p1");
    var result = testKit.method(ProductEntity::recordOrder)
        .invoke(new ProductEntity.RecordOrder("order-1"));

    assertThat(result.isReply()).isTrue();
    assertThat(result.getReply().orderCount()).isEqualTo(1);
  }

  @Test
  void shouldDeduplicateOrders() {
    var testKit = createTestKit("p1");
    testKit.method(ProductEntity::recordOrder)
        .invoke(new ProductEntity.RecordOrder("order-dup"));

    var result = testKit.method(ProductEntity::recordOrder)
        .invoke(new ProductEntity.RecordOrder("order-dup"));

    assertThat(result.isReply()).isTrue();
    assertThat(result.getReply().orderCount()).isEqualTo(1);
  }

  @Test
  void shouldGetProductDetails() {
    var testKit = createTestKit("p1");
    testKit.method(ProductEntity::updateProduct)
        .invoke(new ProductEntity.UpdateProduct("Test Product", "Toys", 15));

    var result = testKit.method(ProductEntity::getProductDetails).invoke();

    assertThat(result.isReply()).isTrue();
    assertThat(result.getReply().name()).isEqualTo("Test Product");
    assertThat(result.getReply().category()).isEqualTo("Toys");
  }

  @Test
  void shouldReturnEmptySocialProofWhenNoCached() {
    var testKit = createTestKit("p1");
    var result = testKit.method(ProductEntity::getSocialProof).invoke();

    assertThat(result.isReply()).isTrue();
    assertThat(result.getReply().message()).isNull();
    assertThat(result.getReply().strategy()).isEqualTo(Strategy.NONE);
  }

  @Test
  void shouldCacheSocialProof() {
    var testKit = createTestKit("p1");
    var result = testKit.method(ProductEntity::cacheSocialProof)
        .invoke(new ProductEntity.CacheSocialProof("47 people viewing this", Strategy.URGENCY));

    assertThat(result.isReply()).isTrue();

    var proof = testKit.method(ProductEntity::getSocialProof).invoke();
    assertThat(proof.getReply().message()).isEqualTo("47 people viewing this");
    assertThat(proof.getReply().strategy()).isEqualTo(Strategy.URGENCY);
  }

  @Test
  void shouldEmitSignalsAggregatedWhenBucketPeriodElapses() throws InterruptedException {
    var testKit = createTestKit("p1");

    // First event — within bucket period, no aggregation
    var result = testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-1", 50));

    assertThat(result.getAllEvents()).hasSize(1);

    // Second event immediately — still within bucket period
    var result2 = testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-2", 30));

    assertThat(result2.getAllEvents()).hasSize(1);

    // Wait for bucket period to elapse
    Thread.sleep(1500);

    // Third event — bucket period elapsed, triggers aggregation
    var result3 = testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-3", 20));

    assertThat(result3.getAllEvents()).hasSize(2);
    result3.getNextEventOfType(ProductEvent.ViewsRecorded.class);
    var aggEvent = result3.getNextEventOfType(ProductEvent.SignalsAggregated.class);
    assertThat(aggEvent.signals().viewCount()).isEqualTo(100); // 50 + 30 + 20
  }

  @Test
  void shouldRotateCountersOnAggregation() throws InterruptedException {
    var testKit = createTestKit("p1");

    testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-1", 50));

    Thread.sleep(1500);

    // Triggers aggregation — counters rotate
    testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-2", 10));

    // After rotation: current=10 (just added after rotate), previous=50+10=60...
    // Actually: addViews(10) happens first making current=60, then rotateCounters
    // makes previous=60, current=0. But the reply returns state AFTER both events applied.
    assertThat(testKit.getState().previousViewCount()).isEqualTo(60);
    assertThat(testKit.getState().currentViewCount()).isEqualTo(0);
  }
}