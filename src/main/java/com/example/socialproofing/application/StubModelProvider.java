package com.example.socialproofing.application;

import akka.javasdk.agent.ModelProvider;
import com.typesafe.config.Config;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stub model provider for load testing — no LLM calls.
 * Returns deterministic social proof responses based on simple keyword matching.
 *
 * Configure in application.conf:
 * akka.javasdk.agent {
 *   model-provider = stub
 *   stub {
 *     provider = "com.example.socialproofing.application.StubModelProvider"
 *     model-name = "stub"
 *     delay-ms = 50
 *   }
 * }
 */
public class StubModelProvider implements ModelProvider.Custom {

  private static final Logger logger = LoggerFactory.getLogger(StubModelProvider.class);
  private final long delayMs;

  public StubModelProvider(Config config) {
    this.delayMs = config.hasPath("delay-ms") ? config.getLong("delay-ms") : 50;
    logger.info("StubModelProvider initialized with {}ms delay", delayMs);
  }

  @Override
  public String modelName() {
    return "stub";
  }

  @Override
  public Object createChatModel() {
    return new StubChatModel(delayMs);
  }

  @Override
  public Object createStreamingChatModel() {
    throw new UnsupportedOperationException("Streaming not supported by stub model");
  }

  private static class StubChatModel implements ChatModel {

    private final long delayMs;

    StubChatModel(long delayMs) {
      this.delayMs = delayMs;
    }

    @Override
    public ChatResponse chat(ChatRequest chatRequest) {
      // Simulate model processing time
      if (delayMs > 0) {
        try {
          Thread.sleep(delayMs);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      }

      // Extract user message to determine strategy
      var userText = chatRequest.messages().stream()
          .filter(m -> m instanceof UserMessage)
          .map(m -> ((UserMessage) m).singleText())
          .findFirst()
          .orElse("");

      var response = selectResponse(userText);

      return ChatResponse.builder()
          .aiMessage(AiMessage.from(response))
          .tokenUsage(new TokenUsage(100, 50))
          .finishReason(FinishReason.STOP)
          .build();
    }

    private String selectResponse(String userText) {
      var text = userText.toLowerCase();

      if (text.contains("stock level: 3") || text.contains("stock level: 2") || text.contains("stock level: 1")) {
        return "{\"message\": \"Only 3 left - selling fast!\", \"strategy\": \"SCARCITY\"}";
      }
      if (text.contains("orders") && extractNumber(text, "orders") > 10) {
        return "{\"message\": \"Bought 15 times today\", \"strategy\": \"VALIDATION\"}";
      }
      if (text.contains("trend: up") && text.contains("3.") || text.contains("4.") || text.contains("5.")) {
        return "{\"message\": \"3x more popular than yesterday\", \"strategy\": \"TRENDING\"}";
      }
      if (extractNumber(text, "views") > 10) {
        return "{\"message\": \"Many people are viewing this right now\", \"strategy\": \"URGENCY\"}";
      }
      return "{\"message\": \"\", \"strategy\": \"NONE\"}";
    }

    private int extractNumber(String text, String before) {
      try {
        int idx = text.indexOf(before);
        if (idx < 0) return 0;
        // Look backwards for the number
        var prefix = text.substring(0, idx).trim();
        var parts = prefix.split("[^0-9]+");
        if (parts.length > 0) {
          return Integer.parseInt(parts[parts.length - 1]);
        }
      } catch (Exception e) {
        // ignore
      }
      return 0;
    }
  }
}