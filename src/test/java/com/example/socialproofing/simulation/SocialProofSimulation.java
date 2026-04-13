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

public class SocialProofSimulation extends Simulation {

  // Demo product catalog — hardcoded with traffic profiles
  record DemoProduct(String id, String name, String category, int stockLevel, TrafficProfile profile) {}

  enum TrafficProfile { HOT, MEDIUM, COLD }

  private static final List<DemoProduct> CATALOG = List.of(
      new DemoProduct("tv-samsung-65", "Samsung 65\" QLED TV", "Electronics & Tech", 12, TrafficProfile.HOT),
      new DemoProduct("laptop-dell-xps", "Dell XPS 15 Laptop", "Electronics & Tech", 25, TrafficProfile.MEDIUM),
      new DemoProduct("headphones-sony", "Sony WH-1000XM5", "Electronics & Tech", 45, TrafficProfile.MEDIUM),
      new DemoProduct("ps6-console", "PlayStation 6", "Electronics & Tech", 3, TrafficProfile.HOT),
      new DemoProduct("garden-set-rattan", "Rattan Garden Furniture Set", "Home & Garden", 8, TrafficProfile.MEDIUM),
      new DemoProduct("bbq-weber", "Weber Spirit BBQ", "Home & Garden", 18, TrafficProfile.MEDIUM),
      new DemoProduct("dyson-v15", "Dyson V15 Vacuum", "Home & Garden", 30, TrafficProfile.MEDIUM),
      new DemoProduct("paint-dulux", "Dulux White Paint 5L", "Home & Garden", 100, TrafficProfile.COLD),
      new DemoProduct("lego-starwars", "LEGO Star Wars Set", "Toys", 15, TrafficProfile.HOT),
      new DemoProduct("barbie-dreamhouse", "Barbie Dreamhouse", "Toys", 20, TrafficProfile.MEDIUM),
      new DemoProduct("nerf-elite", "Nerf Elite 2.0", "Toys", 50, TrafficProfile.COLD),
      new DemoProduct("board-game-catan", "Catan Board Game", "Toys", 35, TrafficProfile.MEDIUM)
  );

  private final String baseUrl = System.getProperty("baseUrl", "http://localhost:9000");

  private final HttpProtocolBuilder httpProtocol = http
      .baseUrl(baseUrl)
      .acceptHeader("application/json")
      .contentTypeHeader("application/json");

  // Scenario 1: Setup — PUT all products to create the catalog
  private final ScenarioBuilder setupScenario = scenario("Product Catalog Setup")
      .exec(session -> {
        // Pick a product for this virtual user iteration
        int idx = (int) (session.userId() % CATALOG.size());
        var product = CATALOG.get(idx);
        return session
            .set("productId", product.id())
            .set("productName", product.name())
            .set("category", product.category())
            .set("stockLevel", product.stockLevel());
      })
      .exec(
          http("PUT Product #{productId}")
              .put("/products/#{productId}")
              .body(StringBody("""
                  {"name": "#{productName}", "category": "#{category}", "stockLevel": #{stockLevel}}
                  """))
              .check(status().is(200))
      );

  // Scenario 2: Steady-state traffic — views and orders based on traffic profile
  private final ScenarioBuilder steadyTrafficScenario = scenario("Steady Traffic")
      .exec(session -> {
        var random = ThreadLocalRandom.current();
        var product = CATALOG.get(random.nextInt(CATALOG.size()));
        int viewCount = switch (product.profile()) {
          case HOT -> random.nextInt(20, 101);
          case MEDIUM -> random.nextInt(5, 31);
          case COLD -> random.nextInt(0, 6);
        };
        boolean sendOrder = switch (product.profile()) {
          case HOT -> random.nextDouble() < 0.4;
          case MEDIUM -> random.nextDouble() < 0.15;
          case COLD -> random.nextDouble() < 0.02;
        };
        return session
            .set("productId", product.id())
            .set("viewCount", viewCount)
            .set("sendOrder", sendOrder);
      })
      .exec(
          http("POST Views #{productId}")
              .post("/ingestion/#{productId}/views")
              .body(StringBody("""
                  {"count": #{viewCount}}
                  """))
              .check(status().is(200))
      )
      .doIf(session -> (boolean) session.get("sendOrder")).then(
          exec(
              http("POST Order #{productId}")
                  .post("/ingestion/#{productId}/orders")
                  .check(status().is(200))
          )
      );

  // Scenario 3: Peak burst — PS6 goes viral
  private final ScenarioBuilder peakScenario = scenario("Peak Burst - PS6 Launch")
      .exec(
          http("POST Peak Views ps6-console")
              .post("/ingestion/ps6-console/views")
              .body(StringBody("""
                  {"count": 500}
                  """))
              .check(status().is(200))
      )
      .exec(
          http("POST Peak Order ps6-console")
              .post("/ingestion/ps6-console/orders")
              .check(status().is(200))
      );

  {
    setUp(
        // Phase 1: Setup catalog (all 12 products)
        setupScenario.injectOpen(atOnceUsers(CATALOG.size()))
            .andThen(
                // Phase 2: Steady traffic for 60 seconds
                steadyTrafficScenario.injectOpen(
                    constantUsersPerSec(2).during(Duration.ofSeconds(60))
                ),
                // Phase 3: Peak burst after 30 seconds
                peakScenario.injectOpen(
                    nothingFor(Duration.ofSeconds(30)),
                    atOnceUsers(10)
                )
            )
    ).protocols(httpProtocol);
  }
}