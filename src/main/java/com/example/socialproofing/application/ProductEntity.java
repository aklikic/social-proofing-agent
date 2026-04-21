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
import java.util.ArrayList;
import java.util.List;

@Component(id = "product")
public class ProductEntity extends EventSourcedEntity<ProductState, ProductEvent> {

  private static final Logger logger = LoggerFactory.getLogger(ProductEntity.class);

  private final String entityId;
  private final Duration persistInterval;
  private final int persistMaxPending;
  private final Duration agentTriggerInterval;
  private final boolean idempotencyKeysEnabled;

  // In-memory pending state — accumulates between persists to reduce journal writes.
  // Lost on passivation/crash, acceptable for social proof signals.
  private int pendingViews = 0;
  private int pendingOrders = 0;
  private List<String> pendingViewKeys = new ArrayList<>();
  private List<String> pendingOrderKeys = new ArrayList<>();
  private Instant lastPersistedAt = Instant.now();

  public ProductEntity(EventSourcedEntityContext context, Config config) {
    this.entityId = context.entityId();
    this.persistInterval = config.getDuration("social-proofing.persist-interval");
    this.persistMaxPending = config.getInt("social-proofing.persist-max-pending");
    this.agentTriggerInterval = config.getDuration("social-proofing.agent-trigger-interval");
    this.idempotencyKeysEnabled = config.getBoolean("social-proofing.idempotency-keys-enabled");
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
    if (idempotencyKeysEnabled && command.idempotencyKey() != null) {
      if (currentState().isViewKeyProcessed(command.idempotencyKey()) || pendingViewKeys.contains(command.idempotencyKey())) {
        return effects().reply(new ViewCount(currentState().currentViewCount() + pendingViews));
      }
      pendingViewKeys.add(command.idempotencyKey());
    }

    pendingViews += command.count();
    return maybeFlush(state -> new ViewCount(state.currentViewCount() + pendingViews));
  }

  public record RecordOrder(String idempotencyKey) {}

  public record OrderCount(int orderCount) {}

  public Effect<OrderCount> recordOrder(RecordOrder command) {
    if (idempotencyKeysEnabled && command.idempotencyKey() != null) {
      if (currentState().isOrderKeyProcessed(command.idempotencyKey()) || pendingOrderKeys.contains(command.idempotencyKey())) {
        return effects().reply(new OrderCount(currentState().currentOrderCount() + pendingOrders));
      }
      pendingOrderKeys.add(command.idempotencyKey());
    }

    pendingOrders += 1;
    return maybeFlush(state -> new OrderCount(state.currentOrderCount() + pendingOrders));
  }

  @SuppressWarnings("unchecked")
  private <T> Effect<T> maybeFlush(java.util.function.Function<ProductState, T> replyFactory) {
    var now = Instant.now();
    var timeDue = Duration.between(lastPersistedAt, now).compareTo(persistInterval) >= 0;
    var countDue = (pendingViews + pendingOrders) >= persistMaxPending;

    if (!timeDue && !countDue) {
      // Throttled — return totals including pending, no persist
      return (Effect<T>) effects().reply(replyFactory.apply(currentState()));
    }

    // Flush pending to events
    var events = new ArrayList<ProductEvent>();

    if (pendingViews > 0) {
      var keys = idempotencyKeysEnabled ? List.copyOf(pendingViewKeys) : List.<String>of();
      events.add(new ProductEvent.ViewsRecorded(pendingViews, keys));
    }
    if (pendingOrders > 0) {
      var keys = idempotencyKeysEnabled ? List.copyOf(pendingOrderKeys) : List.<String>of();
      events.add(new ProductEvent.OrderRecorded(pendingOrders, keys));
    }

    // Check if aggregation is also due
    var stateAfterFlush = currentState();
    if (pendingViews > 0) stateAfterFlush = stateAfterFlush.addViews(pendingViews, List.of());
    if (pendingOrders > 0) stateAfterFlush = stateAfterFlush.addOrders(pendingOrders, List.of());

    if (stateAfterFlush.isAggregationDue(now, agentTriggerInterval)) {
      logger.info("Aggregating {}: views={}, orders={}", entityId, stateAfterFlush.currentViewCount(), stateAfterFlush.currentOrderCount());
      events.add(new ProductEvent.SignalsAggregated(stateAfterFlush.toSignals(), now));
    }

    // Reset pending — new lists to release memory from peak bursts
    pendingViews = 0;
    pendingOrders = 0;
    pendingViewKeys = new ArrayList<>();
    pendingOrderKeys = new ArrayList<>();
    lastPersistedAt = now;

    if (events.isEmpty()) {
      return (Effect<T>) effects().reply(replyFactory.apply(currentState()));
    }

    if (events.size() == 1) {
      return (Effect<T>) effects()
          .persist(events.get(0))
          .thenReply(state -> replyFactory.apply(state));
    } else if (events.size() == 2) {
      return (Effect<T>) effects()
          .persist(events.get(0), events.get(1))
          .thenReply(state -> replyFactory.apply(state));
    } else {
      return (Effect<T>) effects()
          .persist(events.get(0), events.get(1), events.get(2))
          .thenReply(state -> replyFactory.apply(state));
    }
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
          currentState().addViews(e.count(), e.batchKeys());
      case ProductEvent.OrderRecorded e ->
          currentState().addOrders(e.count(), e.batchKeys());
      case ProductEvent.SignalsAggregated e ->
          currentState().rotateCounters(e.aggregatedAt());
      case ProductEvent.SocialProofCached e ->
          currentState().withCachedMessage(new CachedSocialProof(e.message(), e.strategy(), e.generatedAt()));
    };
  }
}