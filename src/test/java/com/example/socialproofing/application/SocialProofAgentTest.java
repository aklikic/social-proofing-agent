package com.example.socialproofing.application;

import akka.javasdk.testkit.TestKit;
import akka.javasdk.testkit.TestKitSupport;
import akka.javasdk.testkit.TestModelProvider;
import akka.javasdk.JsonSupport;
import com.example.socialproofing.domain.ProductSignals;
import com.example.socialproofing.domain.Strategy;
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
        "47 people are viewing this right now", Strategy.URGENCY);
    agentModel.fixedResponse(JsonSupport.encodeToString(response));

    var signals = new ProductSignals("ps6-console", 47, 2, TrendDirection.STABLE, 1.0);
    var result = componentClient
        .forAgent()
        .inSession("test-urgency")
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    assertThat(result.strategy()).isEqualTo(Strategy.URGENCY);
    assertThat(result.message()).contains("47");
  }

  @Test
  void shouldSelectValidationForHighOrdersLowViews() {
    var response = new SocialProofAgent.SocialProofResponse(
        "Bought 15 times today", Strategy.VALIDATION);
    agentModel.fixedResponse(JsonSupport.encodeToString(response));

    var signals = new ProductSignals("lego-starwars", 8, 15, TrendDirection.STABLE, 1.0);
    var result = componentClient
        .forAgent()
        .inSession("test-validation")
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    assertThat(result.strategy()).isEqualTo(Strategy.VALIDATION);
  }

  @Test
  void shouldSelectScarcityForLowStock() {
    var response = new SocialProofAgent.SocialProofResponse(
        "Only 3 left - selling fast!", Strategy.SCARCITY);
    agentModel.fixedResponse(JsonSupport.encodeToString(response));

    var signals = new ProductSignals("ps6-console", 30, 10, TrendDirection.UP, 2.0);
    var result = componentClient
        .forAgent()
        .inSession("test-scarcity")
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    assertThat(result.strategy()).isEqualTo(Strategy.SCARCITY);
  }

  @Test
  void shouldSelectTrendingForHighMultiplier() {
    var response = new SocialProofAgent.SocialProofResponse(
        "3x more popular than yesterday", Strategy.TRENDING);
    agentModel.fixedResponse(JsonSupport.encodeToString(response));

    var signals = new ProductSignals("bbq-weber", 60, 5, TrendDirection.UP, 3.5);
    var result = componentClient
        .forAgent()
        .inSession("test-trending")
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    assertThat(result.strategy()).isEqualTo(Strategy.TRENDING);
  }

  @Test
  void shouldSuppressForLowActivity() {
    var response = new SocialProofAgent.SocialProofResponse("", Strategy.NONE);
    agentModel.fixedResponse(JsonSupport.encodeToString(response));

    var signals = new ProductSignals("paint-dulux", 1, 0, TrendDirection.STABLE, 1.0);
    var result = componentClient
        .forAgent()
        .inSession("test-suppress")
        .method(SocialProofAgent::generateMessage)
        .invoke(signals);

    assertThat(result.strategy()).isEqualTo(Strategy.NONE);
    assertThat(result.message()).isEmpty();
  }
}