package com.example.socialproofing.api;

import akka.javasdk.testkit.TestKit;
import akka.javasdk.testkit.TestKitSupport;
import com.example.socialproofing.application.ProductEntity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IngestionEndpointIntegrationTest extends TestKitSupport {

  @Override
  protected TestKit.Settings testKitSettings() {
    return TestKit.Settings.DEFAULT
        .withAdditionalConfig("""
            social-proofing {
              view-window = 5s
              order-window = 10s
              bucket-size = 2s
              retention = 10s
              min-views = 3
              min-orders = 0
            }
            """);
  }

  @Test
  void shouldRecordViewsAndReturnCount() {
    var response = httpClient.POST("/ingestion/test-product-1/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest(null, 50))
        .responseBodyAs(ProductEntity.ViewCount.class)
        .invoke();

    assertThat(response.status().isSuccess()).isTrue();
    assertThat(response.body().viewCount()).isEqualTo(50);

    // Record more views
    var response2 = httpClient.POST("/ingestion/test-product-1/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest(null, 30))
        .responseBodyAs(ProductEntity.ViewCount.class)
        .invoke();

    assertThat(response2.body().viewCount()).isEqualTo(80);
  }

  @Test
  void shouldRecordOrderAndReturnCount() {
    var response = httpClient.POST("/ingestion/test-product-2/orders")
        .withRequestBody(new IngestionEndpoint.RecordOrderRequest(null))
        .responseBodyAs(ProductEntity.OrderCount.class)
        .invoke();

    assertThat(response.status().isSuccess()).isTrue();
    assertThat(response.body().orderCount()).isEqualTo(1);

    // Record another order
    var response2 = httpClient.POST("/ingestion/test-product-2/orders")
        .withRequestBody(new IngestionEndpoint.RecordOrderRequest(null))
        .responseBodyAs(ProductEntity.OrderCount.class)
        .invoke();

    assertThat(response2.body().orderCount()).isEqualTo(2);
  }

  @Test
  void shouldPartitionByProduct() {
    httpClient.POST("/ingestion/product-a/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest(null, 10))
        .responseBodyAs(ProductEntity.ViewCount.class)
        .invoke();

    httpClient.POST("/ingestion/product-b/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest(null, 20))
        .responseBodyAs(ProductEntity.ViewCount.class)
        .invoke();

    var responseA = httpClient.POST("/ingestion/product-a/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest(null, 5))
        .responseBodyAs(ProductEntity.ViewCount.class)
        .invoke();

    assertThat(responseA.body().viewCount()).isEqualTo(15);
  }

  @Test
  void shouldDeduplicateWithIdempotencyKey() {
    httpClient.POST("/ingestion/test-product-3/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest("idem-key-1", 50))
        .responseBodyAs(ProductEntity.ViewCount.class)
        .invoke();

    // Same key again — should not double-count
    var response = httpClient.POST("/ingestion/test-product-3/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest("idem-key-1", 50))
        .responseBodyAs(ProductEntity.ViewCount.class)
        .invoke();

    assertThat(response.body().viewCount()).isEqualTo(50); // not 100
  }
}