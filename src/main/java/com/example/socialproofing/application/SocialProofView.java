package com.example.socialproofing.application;

import akka.javasdk.annotations.Component;
import akka.javasdk.annotations.Consume;
import akka.javasdk.annotations.Query;
import akka.javasdk.view.TableUpdater;
import akka.javasdk.view.View;
import com.example.socialproofing.domain.ProductEvent;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Component(id = "social-proof-view")
public class SocialProofView extends View {

  public record ProductEntry(
      String productId,
      String name,
      String category,
      int stockLevel,
      int viewCount,
      int orderCount,
      Optional<String> message,
      Optional<String> strategy,
      Optional<Instant> generatedAt) {

    public ProductEntry withProduct(String name, String category, int stockLevel) {
      return new ProductEntry(productId, name, category, stockLevel, viewCount, orderCount, message, strategy, generatedAt);
    }

    public ProductEntry withSignals(int viewCount, int orderCount) {
      return new ProductEntry(productId, name, category, stockLevel, viewCount, orderCount, message, strategy, generatedAt);
    }

    public ProductEntry withSocialProof(String message, String strategy, Instant generatedAt) {
      return new ProductEntry(productId, name, category, stockLevel, viewCount, orderCount, Optional.of(message), Optional.of(strategy), Optional.of(generatedAt));
    }
  }

  public record ProductEntries(List<ProductEntry> products) {}

  public record ProductPage(List<ProductEntry> products, String nextPageToken, boolean hasMore) {}

  public record PageRequest(String pageToken) {}

  @Consume.FromEventSourcedEntity(ProductEntity.class)
  public static class ProductUpdater extends TableUpdater<ProductEntry> {

    public Effect<ProductEntry> onEvent(ProductEvent event) {
      var entityId = updateContext().eventSubject().orElse("");
      return switch (event) {
        case ProductEvent.ProductUpdated e -> {
          var current = rowState();
          if (current == null) {
            yield effects().updateRow(new ProductEntry(
                entityId, e.name(), e.category(), e.stockLevel(), 0, 0, Optional.empty(), Optional.empty(), Optional.empty()));
          } else {
            yield effects().updateRow(current.withProduct(e.name(), e.category(), e.stockLevel()));
          }
        }
        case ProductEvent.SignalsAggregated e -> {
          var current = rowState();
          if (current == null) {
            yield effects().updateRow(new ProductEntry(
                entityId, "", "", 0, e.signals().viewCount(), e.signals().orderCount(), Optional.empty(), Optional.empty(), Optional.empty()));
          } else {
            yield effects().updateRow(current.withSignals(e.signals().viewCount(), e.signals().orderCount()));
          }
        }
        case ProductEvent.SocialProofCached e ->
            effects().updateRow(rowState().withSocialProof(e.message(), e.strategy().name(), e.generatedAt()));
        default -> effects().ignore();
      };
    }
  }

  @Query("SELECT * AS products FROM social_proof_view")
  public QueryEffect<ProductEntries> getProducts() {
    return queryResult();
  }

  @Query("""
      SELECT * AS products,
             next_page_token() AS nextPageToken,
             has_more() AS hasMore
      FROM social_proof_view
      OFFSET page_token_offset(:pageToken)
      LIMIT 20
      """)
  public QueryEffect<ProductPage> getProductsPage(PageRequest request) {
    return queryResult();
  }

  @Query(value = "SELECT * FROM social_proof_view", streamUpdates = true)
  public QueryStreamEffect<ProductEntry> streamProducts() {
    return queryStreamResult();
  }
}