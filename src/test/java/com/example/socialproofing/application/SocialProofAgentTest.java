package com.example.socialproofing.application;

import akka.javasdk.testkit.TestKit;
import akka.javasdk.testkit.TestKitSupport;
import akka.javasdk.testkit.TestModelProvider;
import akka.javasdk.JsonSupport;
import com.example.socialproofing.domain.ProductSignals;

import com.example.socialproofing.domain.TrendDirection;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SocialProofAgentTest extends TestKitSupport {

  private final TestModelProvider agentModel = new TestModelProvider();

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
            """)
        .withModelProvider(SocialProofAgent.class, agentModel);
  }

  @Test
  void shouldSelectUrgencyForHighViewsLowOrders() {
    var response = new SocialProofAgent.SocialProofResponse(
        "47 people are viewing this right now", "URGENCY");
    agentModel.fixedResponse(JsonSupport.encodeToString(response));

    var signals = new ProductSignals("ps6-console", "PlayStation 6", "Electronics & Tech", 3, 47, 2, TrendDirection.STABLE, 1.0);
    var result = componentClient
        .forAgent()
        .inSession("test-urgency")
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    assertThat(result.strategy()).isEqualTo("URGENCY");
    assertThat(result.message()).contains("47");
  }

  @Test
  void shouldSelectValidationForHighOrdersLowViews() {
    var response = new SocialProofAgent.SocialProofResponse(
        "Bought 15 times today", "VALIDATION");
    agentModel.fixedResponse(JsonSupport.encodeToString(response));

    var signals = new ProductSignals("lego-starwars", "LEGO Star Wars Set", "Toys", 15, 8, 15, TrendDirection.STABLE, 1.0);
    var result = componentClient
        .forAgent()
        .inSession("test-validation")
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    assertThat(result.strategy()).isEqualTo("VALIDATION");
  }

  @Test
  void shouldSelectScarcityForLowStock() {
    var response = new SocialProofAgent.SocialProofResponse(
        "Only 3 left - selling fast!", "SCARCITY");
    agentModel.fixedResponse(JsonSupport.encodeToString(response));

    var signals = new ProductSignals("ps6-console", "PlayStation 6", "Electronics & Tech", 3, 30, 10, TrendDirection.UP, 2.0);
    var result = componentClient
        .forAgent()
        .inSession("test-scarcity")
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    assertThat(result.strategy()).isEqualTo("SCARCITY");
  }

  @Test
  void shouldSelectTrendingForHighMultiplier() {
    var response = new SocialProofAgent.SocialProofResponse(
        "3x more popular than yesterday", "TRENDING");
    agentModel.fixedResponse(JsonSupport.encodeToString(response));

    var signals = new ProductSignals("bbq-weber", "Weber Spirit BBQ", "Home & Garden", 18, 60, 5, TrendDirection.UP, 3.5);
    var result = componentClient
        .forAgent()
        .inSession("test-trending")
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    assertThat(result.strategy()).isEqualTo("TRENDING");
  }

  @Test
  void shouldSuppressForLowActivity() {
    var response = new SocialProofAgent.SocialProofResponse("", "NONE");
    agentModel.fixedResponse(JsonSupport.encodeToString(response));

    var signals = new ProductSignals("paint-dulux", "Dulux White Paint 5L", "Home & Garden", 100, 1, 0, TrendDirection.STABLE, 1.0);
    var result = componentClient
        .forAgent()
        .inSession("test-suppress")
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    assertThat(result.strategy()).isEqualTo("NONE");
    assertThat(result.message()).isEmpty();
  }
}