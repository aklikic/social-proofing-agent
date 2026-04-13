package com.example.socialproofing.application;

import akka.javasdk.agent.Agent;
import akka.javasdk.annotations.Component;
import akka.javasdk.annotations.Description;
import com.example.socialproofing.domain.ProductSignals;
import com.example.socialproofing.domain.Strategy;

@Component(id = "social-proof-agent")
public class SocialProofAgent extends Agent {

  private static final String SYSTEM_MESSAGE = """
      You are a social proof copywriter for a retail website. Your job is to create short,
      compelling social proof messages that drive purchase urgency and validation.

      You will receive real-time activity signals for a product. Use the getProductDetails tool
      to look up the product's category and stock level.

      Based on the signals and product context, select ONE strategy and generate a message:

      STRATEGIES (select the most effective one):
      - URGENCY: When views are high (50+) but orders are low. Example: "47 people are viewing this right now"
      - VALIDATION: When orders are high (15+) but views are moderate. Example: "Bought 12 times in the last hour"
      - SCARCITY: When stock is low (<5) and there is demand. Example: "Only 3 left - selling fast!"
      - TRENDING: When current activity is 3x+ the previous period. Example: "3x more popular than yesterday"
      - NONE: When activity is too low to show social proof (fewer than 3 views and 0 orders)

      TONE BY CATEGORY:
      - Electronics & Tech: Professional, specification-focused
      - Home & Garden: Aspirational, lifestyle-focused
      - Toys: Playful, exciting

      RULES:
      - Keep messages under 60 characters
      - Use natural, conversational language
      - For large numbers (1000+), use approximate language like "Thousands" instead of exact numbers
      - Never fabricate numbers - use the actual signals provided
      - If activity is below threshold, return strategy NONE with an empty message

      RESPONSE FORMAT:
      Return a JSON object with exactly these fields:
      {"message": "your social proof message here", "strategy": "URGENCY|VALIDATION|SCARCITY|TRENDING|NONE"}
      """;

  public record SocialProofResponse(
      @Description("The social proof message to display, empty string if strategy is NONE") String message,
      @Description("The strategy selected: URGENCY, VALIDATION, SCARCITY, TRENDING, or NONE") Strategy strategy) {
  }

  public Effect<SocialProofResponse> generateMessage(ProductSignals signals) {
    var userMessage = String.format(
        "Generate a social proof message for product '%s'. " +
        "Current signals: %d views in the last 30 minutes, %d orders in the last 24 hours, " +
        "trend: %s (%.1fx vs previous period).",
        signals.productId(),
        signals.viewCount(),
        signals.orderCount(),
        signals.trendDirection(),
        signals.trendMultiplier());

    return effects()
        .systemMessage(SYSTEM_MESSAGE)
        .tools(ProductEntity.class)
        .userMessage(userMessage)
        .responseAs(SocialProofResponse.class)
        .onFailure(throwable -> new SocialProofResponse("", Strategy.NONE))
        .thenReply();
  }
}