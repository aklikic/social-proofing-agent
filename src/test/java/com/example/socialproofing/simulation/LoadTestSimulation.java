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
 * 10-minute load test simulating realistic retail traffic patterns.
 *
 * Timeline (10 min total):
 *   0:00 - 0:30  Setup: create products
 *   0:30 - 2:30  Warm-up: ramp writes from 0 to writeRate, reads from 0 to readRate
 *   2:30 - 6:00  Sustained: steady writes + reads + mixed orders
 *   6:00 - 7:00  Peak burst: spike writes to peakWriteRate, reads to peakReadRate
 *   7:00 - 9:00  Cool-down: back to sustained rates
 *   9:00 - 10:00 Drain: ramp down to zero
 *
 * Run with: mvn gatling:test -Dgatling.simulationClass=com.example.socialproofing.simulation.LoadTestSimulation
 *
 * Parameters (all overridable via -D):
 *   baseUrl       (default: http://localhost:9000)
 *   productCount  (default: 100)
 *   writeRate     (default: 500)    sustained writes/sec
 *   peakWriteRate (default: 5000)   peak burst writes/sec
 *   readRate      (default: 700)    sustained reads/sec
 *   peakReadRate  (default: 3000)   peak burst reads/sec
 *   orderRatio    (default: 20)     1 order per N view requests
 */
public class LoadTestSimulation extends Simulation {

  private final String baseUrl = getConfig("baseUrl", "http://localhost:9000");
  private final int productCount = Integer.parseInt(getConfig("productCount", "100"));
  private final int writeRate = Integer.parseInt(getConfig("writeRate", "500"));
  private final int peakWriteRate = Integer.parseInt(getConfig("peakWriteRate", "5000"));
  private final int readRate = Integer.parseInt(getConfig("readRate", "700"));
  private final int peakReadRate = Integer.parseInt(getConfig("peakReadRate", "3000"));
  private final int orderRatio = Integer.parseInt(getConfig("orderRatio", "20"));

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

  // --- Reusable exec chains (not scenarios — avoids duplicate name issue) ---

  private ScenarioBuilder viewScenario(String name) {
    return scenario(name)
        .exec(session -> {
          var productId = "product-" + ThreadLocalRandom.current().nextInt(productCount);
          return session.set("productId", productId);
        })
        .exec(
            http("POST View")
                .post("/ingestion/#{productId}/views")
                .body(StringBody("{\"count\": 1}"))
                .check(status().is(200))
        );
  }

  private ScenarioBuilder orderScenario(String name) {
    return scenario(name)
        .exec(session -> {
          var productId = "product-" + ThreadLocalRandom.current().nextInt(productCount);
          return session.set("productId", productId);
        })
        .exec(
            http("POST Order")
                .post("/ingestion/#{productId}/orders")
                .body(StringBody("{}"))
                .check(status().is(200))
        );
  }

  private ScenarioBuilder readScenario(String name) {
    return scenario(name)
        .exec(session -> {
          var productId = "product-" + ThreadLocalRandom.current().nextInt(productCount);
          return session.set("productId", productId);
        })
        .exec(
            http("GET Social Proof")
                .get("/social-proof/#{productId}")
                .check(status().is(200))
        );
  }

  private ScenarioBuilder listScenario(String name) {
    return scenario(name)
        .exec(
            http("GET Products")
                .get("/social-proof/products")
                .check(status().is(200))
        );
  }

  // Setup: create product catalog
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
          http("PUT Product")
              .put("/products/#{productId}")
              .body(StringBody("""
                  {"name": "#{productName}", "category": "#{category}", "stockLevel": #{stockLevel}}
                  """))
              .check(status().is(200))
      );

  {
    int orderRate = Math.max(1, writeRate / orderRatio);
    int peakOrderRate = Math.max(1, peakWriteRate / orderRatio);
    int listRate = Math.max(1, readRate / 100);

    setUp(
        // Phase 1: Setup (0:00 - 0:30)
        setupScenario.injectOpen(
            rampUsers(productCount).during(Duration.ofSeconds(30))
        ).andThen(
            // Phase 2: Warm-up (0:30 - 2:30)
            viewScenario("Warm-up Views").injectOpen(
                rampUsersPerSec(1).to(writeRate).during(Duration.ofSeconds(120))
            ),
            orderScenario("Warm-up Orders").injectOpen(
                rampUsersPerSec(1).to(orderRate).during(Duration.ofSeconds(120))
            ),
            readScenario("Warm-up Reads").injectOpen(
                rampUsersPerSec(1).to(readRate).during(Duration.ofSeconds(120))
            ),
            listScenario("Warm-up List").injectOpen(
                rampUsersPerSec(1).to(listRate).during(Duration.ofSeconds(120))
            )
        ).andThen(
            // Phase 3: Sustained (2:30 - 6:00)
            viewScenario("Sustained Views").injectOpen(
                constantUsersPerSec(writeRate).during(Duration.ofSeconds(210))
            ),
            orderScenario("Sustained Orders").injectOpen(
                constantUsersPerSec(orderRate).during(Duration.ofSeconds(210))
            ),
            readScenario("Sustained Reads").injectOpen(
                constantUsersPerSec(readRate).during(Duration.ofSeconds(210))
            ),
            listScenario("Sustained List").injectOpen(
                constantUsersPerSec(listRate).during(Duration.ofSeconds(210))
            )
        ).andThen(
            // Phase 4: Peak burst (6:00 - 7:00)
            viewScenario("Peak Views").injectOpen(
                rampUsersPerSec(writeRate).to(peakWriteRate).during(Duration.ofSeconds(15)),
                constantUsersPerSec(peakWriteRate).during(Duration.ofSeconds(30)),
                rampUsersPerSec(peakWriteRate).to(writeRate).during(Duration.ofSeconds(15))
            ),
            orderScenario("Peak Orders").injectOpen(
                rampUsersPerSec(orderRate).to(peakOrderRate).during(Duration.ofSeconds(15)),
                constantUsersPerSec(peakOrderRate).during(Duration.ofSeconds(30)),
                rampUsersPerSec(peakOrderRate).to(orderRate).during(Duration.ofSeconds(15))
            ),
            readScenario("Peak Reads").injectOpen(
                rampUsersPerSec(readRate).to(peakReadRate).during(Duration.ofSeconds(15)),
                constantUsersPerSec(peakReadRate).during(Duration.ofSeconds(30)),
                rampUsersPerSec(peakReadRate).to(readRate).during(Duration.ofSeconds(15))
            ),
            listScenario("Peak List").injectOpen(
                constantUsersPerSec(listRate).during(Duration.ofSeconds(60))
            )
        ).andThen(
            // Phase 5: Cool-down (7:00 - 9:00)
            viewScenario("Cool-down Views").injectOpen(
                constantUsersPerSec(writeRate).during(Duration.ofSeconds(120))
            ),
            orderScenario("Cool-down Orders").injectOpen(
                constantUsersPerSec(orderRate).during(Duration.ofSeconds(120))
            ),
            readScenario("Cool-down Reads").injectOpen(
                constantUsersPerSec(readRate).during(Duration.ofSeconds(120))
            ),
            listScenario("Cool-down List").injectOpen(
                constantUsersPerSec(listRate).during(Duration.ofSeconds(120))
            )
        ).andThen(
            // Phase 6: Drain (9:00 - 10:00)
            viewScenario("Drain Views").injectOpen(
                rampUsersPerSec(writeRate).to(1).during(Duration.ofSeconds(60))
            ),
            orderScenario("Drain Orders").injectOpen(
                rampUsersPerSec(orderRate).to(1).during(Duration.ofSeconds(60))
            ),
            readScenario("Drain Reads").injectOpen(
                rampUsersPerSec(readRate).to(1).during(Duration.ofSeconds(60))
            )
        )
    ).protocols(httpProtocol)
        .assertions(
            global().responseTime().percentile3().lt(500),   // p95 < 500ms
            global().successfulRequests().percent().gt(99.0)  // >99% success
        );
  }
}