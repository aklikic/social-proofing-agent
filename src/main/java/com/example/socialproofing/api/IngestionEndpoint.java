package com.example.socialproofing.api;

import akka.javasdk.annotations.Acl;
import akka.javasdk.annotations.http.HttpEndpoint;
import akka.javasdk.annotations.http.Post;
import akka.javasdk.client.ComponentClient;
import com.example.socialproofing.application.ProductEntity;

import java.util.UUID;

@HttpEndpoint("/ingestion")
@Acl(allow = @Acl.Matcher(principal = Acl.Principal.ALL))
public class IngestionEndpoint {

  private final ComponentClient componentClient;

  public IngestionEndpoint(ComponentClient componentClient) {
    this.componentClient = componentClient;
  }

  public record RecordViewsRequest(String idempotencyKey, int count) {}

  @Post("/{productId}/views")
  public ProductEntity.ViewCount recordViews(String productId, RecordViewsRequest request) {
    var key = request.idempotencyKey() != null ? request.idempotencyKey() : UUID.randomUUID().toString();
    return componentClient
        .forEventSourcedEntity(productId)
        .method(ProductEntity::recordViews)
        .invoke(new ProductEntity.RecordViews(key, request.count()));
  }

  public record RecordOrderRequest(String idempotencyKey) {}

  @Post("/{productId}/orders")
  public ProductEntity.OrderCount recordOrder(String productId, RecordOrderRequest request) {
    var key = request != null && request.idempotencyKey() != null ? request.idempotencyKey() : UUID.randomUUID().toString();
    return componentClient
        .forEventSourcedEntity(productId)
        .method(ProductEntity::recordOrder)
        .invoke(new ProductEntity.RecordOrder(key));
  }
}