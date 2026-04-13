package com.example.socialproofing.application;

import akka.javasdk.agent.Agent;
import akka.javasdk.annotations.Component;
import akka.javasdk.annotations.Description;
import akka.javasdk.annotations.FunctionTool;
import akka.javasdk.client.ComponentClient;
import com.example.socialproofing.domain.ProductSignals;
import com.example.socialproofing.domain.Strategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component(id = "social-proof-agent")
public class SocialProofAgent extends Agent {

  private static final Logger logger = LoggerFactory.getLogger(SocialProofAgent.class);

  private static final String SYSTEM_MESSAGE = """
      You are a social proof copywriter for a retail website. Your job is to create short,
      compelling social proof messages that drive purchase urgency and validation.

      You will receive activity signals for a product. Use the getProductDetails tool to look up
      the product's name, category, and stock level before selecting a strategy.

      STRATEGIES (select the most effective one):
      - URGENCY: When views are high (50+) but orders are low. Example: "47 people are viewing this right now"
      - VALIDATION: When orders are high (15+) but views are moderate. Example: "Bought 12 times in the last hour"
      - SCARCITY: When stock is low (<5) and there is demand. Example: "Only 3 left - selling fast!"
      - TRENDING: When current activity is 3x+ the previous period. Example: "3x more popular than yesterday"
      - NONE: Only when there are 0 views and 0 orders (no activity at all)

      TONE BY CATEGORY:
      - Electronics & Tech: Professional, specification-focused
      - Home & Garden: Aspirational, lifestyle-focused
      - Toys: Playful, exciting

      RULES:
      - Keep messages under 60 characters
      - Use natural, conversational language
      - For large numbers (1000+), use approximate language like "Thousands" instead of exact numbers
      - Never fabricate numbers - use the actual signals provided
      - If stock is very low (<5) and there is any demand, ALWAYS prefer SCARCITY strategy
      - If activity is below threshold, return strategy NONE with an empty message

      RESPONSE FORMAT (strictly JSON, no other text):
      {"message": "your message here", "strategy": "URGENCY|VALIDATION|SCARCITY|TRENDING|NONE"}
      """;

  private final ComponentClient componentClient;

  public SocialProofAgent(ComponentClient componentClient) {
    this.componentClient = componentClient;
  }

  public record SocialProofResponse(
      @Description("The social proof message to display, empty string if strategy is NONE") String message,
      @Description("The strategy selected: URGENCY, VALIDATION, SCARCITY, TRENDING, or NONE") String strategy) {

    public Strategy strategyEnum() {
      try {
        return Strategy.valueOf(strategy);
      } catch (Exception e) {
        return Strategy.NONE;
      }
    }
  }

  public Effect<SocialProofResponse> generateMessage(ProductSignals signals) {
    var userMessage = String.format(
        "Product '%s': %d views, %d orders, trend: %s (%.1fx vs previous period).",
        signals.productId(),
        signals.viewCount(),
        signals.orderCount(),
        signals.trendDirection(),
        signals.trendMultiplier());

    return effects()
        .systemMessage(SYSTEM_MESSAGE)
        .userMessage(userMessage)
        .responseAs(SocialProofResponse.class)
        .onFailure(throwable -> {
          logger.error("Agent failed for product {}: {}", signals.productId(), throwable.getMessage(), throwable);
          return new SocialProofResponse("", "NONE");
        })
        .thenReply();
  }

  @FunctionTool(description = "Get product catalog details including name, category, and stock level for a given product ID")
  private String getProductDetails(
      @Description("The product ID to look up") String productId) {
    logger.info("Getting product details for {}", productId);
    var details = componentClient
        .forEventSourcedEntity(productId)
        .method(ProductEntity::getProductDetails)
        .invoke();
    return "name: %s, category: %s, stockLevel: %d".formatted(
        details.name(), details.category(), details.stockLevel());
  }
}