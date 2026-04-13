package com.example.socialproofing.application;

import akka.Done;
import akka.javasdk.annotations.Component;
import akka.javasdk.eventsourcedentity.EventSourcedEntity;
import akka.javasdk.eventsourcedentity.EventSourcedEntityContext;
import com.example.socialproofing.domain.*;
import com.typesafe.config.Config;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;

@Component(id = "product")
public class ProductEntity extends EventSourcedEntity<ProductState, ProductEvent> {

  private static final Logger logger = LoggerFactory.getLogger(ProductEntity.class);

  private final String entityId;
  private final Duration bucketSize;

  private int viewCounter = 0;
  private int orderCounter = 0;
  public ProductEntity(EventSourcedEntityContext context, Config config) {
    this.entityId = context.entityId();
    this.bucketSize = config.getDuration("social-proofing.bucket-size");
  }

  @Override
  public ProductState emptyState() {
    return ProductState.empty(entityId);
  }

  // --- Commands ---

  public record UpdateProduct(String name, String category, int stockLevel) {}

  public Effect<Done> updateProduct(UpdateProduct command) {
    var event = new ProductEvent.ProductUpdated(command.name(), command.category(), command.stockLevel());
    return effects()
        .persist(event)
        .thenReply(__ -> Done.getInstance());
  }

  public record RecordViews(String idempotencyKey, int count) {}

  public record ViewCount(int viewCount) {}

  public Effect<ViewCount> recordViews(RecordViews command) {
    if (command.count() <= 0) {
      return effects().error("View count must be greater than zero");
    }
    if (currentState().isViewKeyProcessed(command.idempotencyKey())) {
      return effects().reply(new ViewCount(currentState().currentViewCount()));
    }
    var now = Instant.now();
    var newState = currentState().addViews(command.count(), command.idempotencyKey());
    var viewEvent = new ProductEvent.ViewsRecorded(command.count(), command.idempotencyKey());

    if (newState.isAggregationDue(now, bucketSize)) {
      logger.info("recordViews {}: toAdd:{}/current{}", entityId, command.count(), viewCounter);
      viewCounter = viewCounter + command.count();
      var signals = newState.toSignals();
      var aggEvent = new ProductEvent.SignalsAggregated(signals, now);
      return effects()
          .persist(viewEvent, aggEvent)
          .thenReply(state -> new ViewCount(state.currentViewCount()));
    }

    return effects()
        .persist(viewEvent)
        .thenReply(state -> new ViewCount(state.currentViewCount()));
  }

  public record RecordOrder(String idempotencyKey) {}

  public record OrderCount(int orderCount) {}

  public Effect<OrderCount> recordOrder(RecordOrder command) {
    if (currentState().isOrderKeyProcessed(command.idempotencyKey())) {
      return effects().reply(new OrderCount(currentState().currentOrderCount()));
    }
    var now = Instant.now();
    var newState = currentState().addOrder(command.idempotencyKey());
    var orderEvent = new ProductEvent.OrderRecorded(command.idempotencyKey());

    if (newState.isAggregationDue(now, bucketSize)) {
      logger.info("recordOrder {}: {}", entityId, orderCounter);
      orderCounter = orderCounter + 1;
      var signals = newState.toSignals();
      var aggEvent = new ProductEvent.SignalsAggregated(signals, now);
      return effects()
          .persist(orderEvent, aggEvent)
          .thenReply(state -> new OrderCount(state.currentOrderCount()));
    }

    return effects()
        .persist(orderEvent)
        .thenReply(state -> new OrderCount(state.currentOrderCount()));
  }

  public record ProductDetails(String productId, String name, String category, int stockLevel) {}

  public ReadOnlyEffect<ProductDetails> getProductDetails() {
    var state = currentState();
    return effects().reply(new ProductDetails(state.productId(), state.name(), state.category(), state.stockLevel()));
  }

  public ReadOnlyEffect<CachedSocialProof> getSocialProof() {
    var cached = currentState().cachedMessage();
    if (cached == null) {
      return effects().reply(new CachedSocialProof(null, Strategy.NONE, null));
    }
    return effects().reply(cached);
  }

  public record CacheSocialProof(String message, Strategy strategy) {}

  public Effect<Done> cacheSocialProof(CacheSocialProof command) {
    var event = new ProductEvent.SocialProofCached(command.message(), command.strategy(), Instant.now());
    return effects()
        .persist(event)
        .thenReply(__ -> Done.getInstance());
  }

  // --- Event handlers ---

  @Override
  public ProductState applyEvent(ProductEvent event) {
    return switch (event) {
      case ProductEvent.ProductUpdated e ->
          currentState().withProduct(e.name(), e.category(), e.stockLevel());
      case ProductEvent.ViewsRecorded e ->
          currentState().addViews(e.count(), e.idempotencyKey());
      case ProductEvent.OrderRecorded e ->
          currentState().addOrder(e.idempotencyKey());
      case ProductEvent.SignalsAggregated e ->
          currentState().rotateCounters(e.aggregatedAt());
      case ProductEvent.SocialProofCached e ->
          currentState().withCachedMessage(new CachedSocialProof(e.message(), e.strategy(), e.generatedAt()));
    };
  }
}