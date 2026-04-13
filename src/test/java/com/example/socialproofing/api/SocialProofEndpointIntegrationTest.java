package com.example.socialproofing.api;

import akka.javasdk.JsonSupport;
import akka.javasdk.testkit.TestKit;
import akka.javasdk.testkit.TestKitSupport;
import akka.javasdk.testkit.TestModelProvider;
import com.example.socialproofing.application.SocialProofAgent;
import com.example.socialproofing.domain.Strategy;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class SocialProofEndpointIntegrationTest extends TestKitSupport {

  private final TestModelProvider agentModel = new TestModelProvider();

  @Override
  protected TestKit.Settings testKitSettings() {
    return TestKit.Settings.DEFAULT
        .withAdditionalConfig("""
            social-proofing {
              view-window = 5s
              order-window = 10s
              bucket-size = 1s
              retention = 10s
              min-views = 3
              min-orders = 0
            }
            """)
        .withModelProvider(SocialProofAgent.class, agentModel);
  }

  @Test
  void shouldReturnCachedSocialProofAfterIngestion() throws InterruptedException {
    var mockResponse = new SocialProofAgent.SocialProofResponse(
        "47 people are viewing this right now", Strategy.URGENCY);
    agentModel.fixedResponse(JsonSupport.encodeToString(mockResponse));

    // Setup product
    httpClient.PUT("/products/test-sp-1")
        .withRequestBody(new ProductEndpoint.UpdateProductRequest("Test TV", "Electronics & Tech", 12))
        .invoke();

    // First ingestion — starts the aggregation clock
    httpClient.POST("/ingestion/test-sp-1/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest(null, 47))
        .invoke();

    // Wait for bucket period to elapse
    Thread.sleep(1500);

    // Second ingestion — triggers SignalsAggregated event
    httpClient.POST("/ingestion/test-sp-1/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest(null, 1))
        .invoke();

    // Wait for consumer to process and cache the social proof
    Awaitility.await()
        .atMost(10, TimeUnit.SECONDS)
        .untilAsserted(() -> {
          var response = httpClient.GET("/social-proof/test-sp-1")
              .responseBodyAs(SocialProofEndpoint.SocialProofResponse.class)
              .invoke();

          assertThat(response.body().message()).isNotNull();
          assertThat(response.body().strategy()).isEqualTo("URGENCY");
        });
  }

  @Test
  void shouldReturnNoMessageForLowActivity() {
    var response = httpClient.GET("/social-proof/nonexistent-product")
        .responseBodyAs(SocialProofEndpoint.SocialProofResponse.class)
        .invoke();

    assertThat(response.body().message()).isNull();
    assertThat(response.body().strategy()).isEqualTo("NONE");
  }

  @Test
  void shouldListProductsViaView() throws InterruptedException {
    var mockResponse = new SocialProofAgent.SocialProofResponse(
        "Bought 5 times today", Strategy.VALIDATION);
    agentModel.fixedResponse(JsonSupport.encodeToString(mockResponse));

    // Setup product
    httpClient.PUT("/products/test-sp-2")
        .withRequestBody(new ProductEndpoint.UpdateProductRequest("LEGO Set", "Toys", 15))
        .invoke();

    // First ingestion — starts the aggregation clock
    httpClient.POST("/ingestion/test-sp-2/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest(null, 10))
        .invoke();

    // Wait for bucket period to elapse
    Thread.sleep(1500);

    // Second ingestion — triggers SignalsAggregated
    httpClient.POST("/ingestion/test-sp-2/views")
        .withRequestBody(new IngestionEndpoint.RecordViewsRequest(null, 1))
        .invoke();

    // Wait for view to be populated
    Awaitility.await()
        .atMost(20, TimeUnit.SECONDS)
        .pollInterval(1, TimeUnit.SECONDS)
        .untilAsserted(() -> {
          var response = httpClient.GET("/social-proof/products")
              .responseBodyAs(com.example.socialproofing.application.SocialProofView.ProductEntries.class)
              .invoke();

          assertThat(response.body().products()).isNotEmpty();
          var product = response.body().products().stream()
              .filter(p -> "test-sp-2".equals(p.productId()))
              .findFirst();
          assertThat(product).isPresent();
          assertThat(product.get().name()).isEqualTo("LEGO Set");
        });
  }
}