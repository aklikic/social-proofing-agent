package com.example.socialproofing.simulation;

import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import io.gatling.javaapi.http.HttpProtocolBuilder;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static io.gatling.javaapi.core.CoreDsl.*;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

/**
 * Demo simulation — 4 products, each with a distinct traffic pattern
 * to showcase all 4 social proof strategies within 60 seconds.
 *
 * PS6 (stock: 3)  → SCARCITY  — moderate views + orders, low stock triggers scarcity
 * BBQ (stock: 18) → VALIDATION — low views, high orders (bought often, not browsed much)
 * LEGO (stock: 15) → TRENDING  — views ramp up sharply mid-simulation
 * Paint (stock: 100) → URGENCY — high steady views, few orders
 */
public class SocialProofSimulation extends Simulation {

  record DemoProduct(String id, String name, String category, int stockLevel) {}

  private static final List<DemoProduct> CATALOG = List.of(
      new DemoProduct("ps6-console", "PlayStation 6", "Electronics & Tech", 3),
      new DemoProduct("bbq-weber", "Weber Spirit BBQ", "Home & Garden", 18),
      new DemoProduct("lego-starwars", "LEGO Star Wars Set", "Toys", 15),
      new DemoProduct("paint-dulux", "Dulux White Paint 5L", "Home & Garden", 100)
  );

  private final String baseUrl = getConfig("baseUrl", "http://localhost:9000");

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

  // Setup — create all 4 products
  private final ScenarioBuilder setupScenario = scenario("Setup")
      .exec(session -> {
        int idx = (int) (session.userId() % CATALOG.size());
        var p = CATALOG.get(idx);
        return session.set("productId", p.id()).set("productName", p.name())
            .set("category", p.category()).set("stockLevel", p.stockLevel());
      })
      .exec(http("PUT #{productId}").put("/products/#{productId}")
          .body(StringBody("""
              {"name": "#{productName}", "category": "#{category}", "stockLevel": #{stockLevel}}
              """))
          .check(status().is(200)));

  // PS6 → SCARCITY: moderate views, some orders, stock=3 does the rest
  private final ScenarioBuilder ps6Traffic = scenario("PS6 - Scarcity")
      .exec(session -> session.set("views", ThreadLocalRandom.current().nextInt(5, 20)))
      .exec(http("PS6 views").post("/ingestion/ps6-console/views")
          .body(StringBody("{\"count\": #{views}}")).check(status().is(200)))
      .exec(http("PS6 order").post("/ingestion/ps6-console/orders")
          .body(StringBody("{}")).check(status().is(200)));

  // BBQ → VALIDATION: few views, lots of orders
  private final ScenarioBuilder bbqTraffic = scenario("BBQ - Validation")
      .exec(http("BBQ views").post("/ingestion/bbq-weber/views")
          .body(StringBody("{\"count\": 1}")).check(status().is(200)))
      .exec(http("BBQ order").post("/ingestion/bbq-weber/orders")
          .body(StringBody("{}")).check(status().is(200)));

  // LEGO → TRENDING: start slow, then ramp up sharply
  private final ScenarioBuilder legoSlowTraffic = scenario("LEGO - Slow Start")
      .exec(http("LEGO slow views").post("/ingestion/lego-starwars/views")
          .body(StringBody("{\"count\": 2}")).check(status().is(200)));

  private final ScenarioBuilder legoFastTraffic = scenario("LEGO - Ramp Up")
      .exec(http("LEGO fast views").post("/ingestion/lego-starwars/views")
          .body(StringBody("{\"count\": 50}")).check(status().is(200)));

  // Paint → URGENCY: high views, no orders
  private final ScenarioBuilder paintTraffic = scenario("Paint - Urgency")
      .exec(session -> session.set("views", ThreadLocalRandom.current().nextInt(30, 80)))
      .exec(http("Paint views").post("/ingestion/paint-dulux/views")
          .body(StringBody("{\"count\": #{views}}")).check(status().is(200)));

  {
    setUp(
        setupScenario.injectOpen(atOnceUsers(CATALOG.size()))
            .andThen(
                // PS6: steady moderate traffic → SCARCITY (stock=3 drives strategy)
                ps6Traffic.injectOpen(
                    constantUsersPerSec(1).during(Duration.ofSeconds(60))
                ),
                // BBQ: lots of orders, few views → VALIDATION
                bbqTraffic.injectOpen(
                    constantUsersPerSec(2).during(Duration.ofSeconds(60))
                ),
                // LEGO: slow first 30s, then 3x ramp → TRENDING
                legoSlowTraffic.injectOpen(
                    constantUsersPerSec(1).during(Duration.ofSeconds(30))
                ),
                legoFastTraffic.injectOpen(
                    nothingFor(Duration.ofSeconds(30)),
                    constantUsersPerSec(3).during(Duration.ofSeconds(30))
                ),
                // Paint: high views, no orders → URGENCY
                paintTraffic.injectOpen(
                    constantUsersPerSec(1).during(Duration.ofSeconds(60))
                )
            )
    ).protocols(httpProtocol);
  }
}