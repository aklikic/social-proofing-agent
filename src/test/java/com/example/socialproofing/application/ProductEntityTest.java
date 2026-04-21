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
      "social-proofing.persist-interval", "0s",
      "social-proofing.persist-max-pending", "50",
      "social-proofing.agent-trigger-interval", "1s",
      "social-proofing.idempotency-keys-enabled", "true"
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
    assertThat(testKit.getState().currentViewCount()).isEqualTo(50);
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
    assertThat(testKit.getState().currentViewCount()).isEqualTo(50);
  }

  @Test
  void shouldRecordOrder() {
    var testKit = createTestKit("p1");
    testKit.method(ProductEntity::recordOrder)
        .invoke(new ProductEntity.RecordOrder("order-1"));

    assertThat(testKit.getState().currentOrderCount()).isEqualTo(1);
  }

  @Test
  void shouldDeduplicateOrders() {
    var testKit = createTestKit("p1");
    testKit.method(ProductEntity::recordOrder)
        .invoke(new ProductEntity.RecordOrder("order-dup"));

    testKit.method(ProductEntity::recordOrder)
        .invoke(new ProductEntity.RecordOrder("order-dup"));

    assertThat(testKit.getState().currentOrderCount()).isEqualTo(1);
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
  void shouldEmitSignalsAggregatedWhenAgentTriggerIntervalElapses() throws InterruptedException {
    var testKit = createTestKit("p1");

    testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-1", 50));

    testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-2", 30));

    // Wait for agent-trigger-interval to elapse
    Thread.sleep(1500);

    var result3 = testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-3", 20));

    // Should have ViewsRecorded + SignalsAggregated
    assertThat(result3.getAllEvents()).hasSize(2);
    result3.getNextEventOfType(ProductEvent.ViewsRecorded.class);
    var aggEvent = result3.getNextEventOfType(ProductEvent.SignalsAggregated.class);
    assertThat(aggEvent.signals().viewCount()).isEqualTo(100);
  }

  @Test
  void shouldPersistBatchKeysInViewEvent() {
    var testKit = createTestKit("p1");
    var result = testKit.method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews("key-1", 50));

    var event = result.getNextEventOfType(ProductEvent.ViewsRecorded.class);
    assertThat(event.batchKeys()).containsExactly("key-1");
    assertThat(testKit.getState().lastViewBatchKeys()).containsExactly("key-1");
  }
}