package com.example.socialproofing.simulation;

import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import io.gatling.javaapi.http.HttpProtocolBuilder;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import static io.gatling.javaapi.core.CoreDsl.*;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

/**
 * Load test validating throughput requirements.
 * Defaults are tuned for local testing. Scale up for cloud deployment.
 *
 * Run with: mvn gatling:test -Dgatling.simulationClass=com.example.socialproofing.simulation.LoadTestSimulation
 *
 * Parameters (all overridable via -D):
 *   baseUrl       (default: http://localhost:9000)
 *   productCount  (default: 100)
 *   writeRate     (default: 500)    — sustained writes/sec
 *   peakWriteRate (default: 5000)   — peak burst writes/sec
 *   readRate      (default: 700)    — sustained reads/sec
 *   peakReadRate  (default: 3000)   — peak burst reads/sec
 */
public class LoadTestSimulation extends Simulation {

  private final String baseUrl = getConfig("baseUrl", "http://localhost:9000");
  private final int productCount = Integer.parseInt(getConfig("productCount", "100"));
  private final int writeRate = Integer.parseInt(getConfig("writeRate", "500"));
  private final int peakWriteRate = Integer.parseInt(getConfig("peakWriteRate", "5000"));
  private final int readRate = Integer.parseInt(getConfig("readRate", "700"));
  private final int peakReadRate = Integer.parseInt(getConfig("peakReadRate", "3000"));

  private static String getConfig(String key, String defaultValue) {
    String sysProp = System.getProperty(key);
    if (sysProp != null) return sysProp;
    String envVar = System.getenv(key);
    if (envVar != null) return envVar;
    return defaultValue;
  }

  private final HttpProtocolBuilder httpProtocol = http
      .baseUrl(baseUrl)
      .acceptHeader("application/json")
      .contentTypeHeader("application/json");

  private final AtomicInteger setupCounter = new AtomicInteger(0);

  // Phase 1: Setup products
  private final ScenarioBuilder setupScenario = scenario("Setup Products")
      .exec(session -> {
        int idx = setupCounter.getAndIncrement();
        var category = List.of("Electronics & Tech", "Home & Garden", "Toys").get(idx % 3);
        return session
            .set("productId", "product-" + idx)
            .set("productName", "Product " + idx)
            .set("category", category)
            .set("stockLevel", ThreadLocalRandom.current().nextInt(1, 100));
      })
      .exec(
          http("PUT Product #{productId}")
              .put("/products/#{productId}")
              .body(StringBody("""
                  {"name": "#{productName}", "category": "#{category}", "stockLevel": #{stockLevel}}
                  """))
              .check(status().is(200))
      );

  // Phase 2: Sustained ingestion — individual view events (count=1) at target rate
  private final ScenarioBuilder sustainedIngestionScenario = scenario("Sustained Ingestion (500/sec)")
      .exec(session -> {
        var productId = "product-" + ThreadLocalRandom.current().nextInt(productCount);
        return session.set("productId", productId);
      })
      .exec(
          http("POST View #{productId}")
              .post("/ingestion/#{productId}/views")
              .body(StringBody("""
                  {"count": 1}
                  """))
              .check(status().is(200))
      );

  // Phase 3: Peak burst — 50K events/sec spike
  private final ScenarioBuilder peakBurstScenario = scenario("Peak Burst (50K/sec)")
      .exec(session -> {
        var productId = "product-" + ThreadLocalRandom.current().nextInt(productCount);
        return session.set("productId", productId);
      })
      .exec(
          http("POST Peak View #{productId}")
              .post("/ingestion/#{productId}/views")
              .body(StringBody("""
                  {"count": 1}
                  """))
              .check(status().is(200))
      );

  // Phase 4: Read load — GET social proof messages
  private final ScenarioBuilder readScenario = scenario("Read Social Proof")
      .exec(session -> {
        var productId = "product-" + ThreadLocalRandom.current().nextInt(productCount);
        return session.set("productId", productId);
      })
      .exec(
          http("GET Social Proof #{productId}")
              .get("/social-proof/#{productId}")
              .check(status().is(200))
      );

  // Phase 5: Peak read — 7K reads/sec
  private final ScenarioBuilder peakReadScenario = scenario("Peak Read (7K/sec)")
      .exec(session -> {
        var productId = "product-" + ThreadLocalRandom.current().nextInt(productCount);
        return session.set("productId", productId);
      })
      .exec(
          http("GET Peak Read #{productId}")
              .get("/social-proof/#{productId}")
              .check(status().is(200))
      );

  {
    setUp(
        // Phase 1: Setup products
        setupScenario.injectOpen(atOnceUsers(productCount))
            .andThen(
                // Phase 2: Sustained write load
                sustainedIngestionScenario.injectOpen(
                    constantUsersPerSec(writeRate).during(Duration.ofSeconds(30))
                ),
                // Phase 3: Peak write burst
                peakBurstScenario.injectOpen(
                    nothingFor(Duration.ofSeconds(15)),
                    rampUsersPerSec(writeRate).to(peakWriteRate).during(Duration.ofSeconds(5)),
                    constantUsersPerSec(peakWriteRate).during(Duration.ofSeconds(5))
                ),
                // Phase 4: Sustained read load
                readScenario.injectOpen(
                    constantUsersPerSec(readRate).during(Duration.ofSeconds(30))
                ),
                // Phase 5: Peak read
                peakReadScenario.injectOpen(
                    nothingFor(Duration.ofSeconds(20)),
                    rampUsersPerSec(readRate).to(peakReadRate).during(Duration.ofSeconds(5)),
                    constantUsersPerSec(peakReadRate).during(Duration.ofSeconds(5))
                )
            )
    ).protocols(httpProtocol)
        .assertions(
            global().responseTime().percentile3().lt(500),  // p95 < 500ms
            global().successfulRequests().percent().gt(99.0) // >99% success
        );
  }
}