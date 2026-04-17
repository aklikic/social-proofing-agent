package com.example.socialproofing.application;

import akka.javasdk.annotations.Component;
import akka.javasdk.annotations.Consume;
import akka.javasdk.client.ComponentClient;
import akka.javasdk.consumer.Consumer;
import com.example.socialproofing.domain.ProductEvent;
import com.example.socialproofing.domain.Strategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

@Component(id = "social-proof-consumer")
@Consume.FromEventSourcedEntity(ProductEntity.class)
public class SocialProofConsumer extends Consumer {

  private static final Logger logger = LoggerFactory.getLogger(SocialProofConsumer.class);

  private final ComponentClient componentClient;

  public SocialProofConsumer(ComponentClient componentClient) {
    this.componentClient = componentClient;
  }

  public Effect onEvent(ProductEvent event) {
    if (!messageContext().hasLocalOrigin()) {
      return effects().ignore();
    }
    return switch (event) {
      case ProductEvent.SignalsAggregated e -> generateSocialProof(e);
      default -> effects().done();
    };
  }

  private Effect generateSocialProof(ProductEvent.SignalsAggregated event) {
    var signals = event.signals();
    logger.info("Signals aggregated for product {}: views={}, orders={}, trend={} ({}x), triggering agent",
        signals.productId(), signals.viewCount(), signals.orderCount(), signals.trendDirection(), signals.trendMultiplier());

    var response = componentClient
        .forAgent()
        .inSession(UUID.randomUUID().toString())
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    var strategy = response.strategyEnum();
    logger.info("Agent returned strategy={} message='{}' for product {}", strategy, response.message(), signals.productId());

    if (strategy != Strategy.NONE) {
      componentClient
          .forEventSourcedEntity(signals.productId())
          .method(ProductEntity::cacheSocialProof)
          .invoke(new ProductEntity.CacheSocialProof(response.message(), strategy));
    }

    return effects().done();
  }
}