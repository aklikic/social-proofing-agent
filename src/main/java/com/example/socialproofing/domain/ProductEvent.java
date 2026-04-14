package com.example.socialproofing.domain;

import akka.javasdk.annotations.TypeName;

import java.time.Instant;
import java.util.List;

public sealed interface ProductEvent {

  @TypeName("product-updated")
  record ProductUpdated(String name, String category, int stockLevel) implements ProductEvent {
  }

  @TypeName("views-recorded")
  record ViewsRecorded(int count, List<String> batchKeys) implements ProductEvent {
  }

  @TypeName("order-recorded")
  record OrderRecorded(int count, List<String> batchKeys) implements ProductEvent {
  }

  @TypeName("signals-aggregated")
  record SignalsAggregated(ProductSignals signals, Instant aggregatedAt) implements ProductEvent {
  }

  @TypeName("social-proof-cached")
  record SocialProofCached(String message, Strategy strategy, Instant generatedAt) implements ProductEvent {
  }
}