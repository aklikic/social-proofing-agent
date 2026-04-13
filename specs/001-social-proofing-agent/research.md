# Research: Social Proofing Agent

## R-001: Sliding Window Aggregation in Event Sourced Entities

**Decision**: Model time-bucketed view counts as a list of `TimeBucket(timestamp, count)` records in entity state. Expire buckets lazily during state computation (filter by current time), not via explicit cleanup events.

**Rationale**: Akka ESE state is rebuilt from events via `applyEvent()` which must be a pure function. Expiry is a read-time concern — filtering expired buckets when computing signals keeps event handling simple and deterministic. No timers or cleanup events needed.

**Alternatives considered**:
- Timer-based cleanup events: Adds complexity, generates unnecessary events in the journal
- Fixed-size circular buffer: Harder to handle variable bucket sizes and clock drift

**Pattern**:
```java
public record ProductState(
    List<TimeBucket> viewBuckets,  // 5-min buckets within 30-min window
    List<Instant> orderTimestamps  // individual timestamps within 24-hr window
) {
    public int viewCountInWindow(Instant now) {
        return viewBuckets.stream()
            .filter(b -> Duration.between(b.timestamp(), now).toMinutes() <= 30)
            .mapToInt(TimeBucket::count)
            .sum();
    }
}
```

## R-002: Trend Direction Calculation

**Decision**: Track all view buckets for 60 minutes (current 30-min window + previous 30-min window). Compare sums to determine trend direction.

**Rationale**: Simple ratio comparison. No additional state structures needed — just filter the same bucket list into two windows.

**Alternatives considered**:
- Separate current/previous window fields: Adds complexity to state rotation
- Exponential moving average: Over-engineered for a demo

## R-003: Caching Strategy for Pre-Computed Messages

**Decision**: Store the cached social proof message directly in the ProductEntity state. A Consumer reacts to signal-change events, calls the SocialProofAgent, and writes the result back to the entity via a command.

**Rationale**: Simplest approach — no separate cache entity needed. The entity already holds all signals and the cached message is just another field in state. The endpoint reads the cached message directly from the entity with no LLM call.

**Alternatives considered**:
- Separate KVE as cache: Adds another entity type with no benefit for this use case
- View as cache: Views are read-only projections, not ideal for write-back from agent
- In-memory cache in endpoint: Not durable, lost on restart

## R-004: Agent Structured Response

**Decision**: Use `responseConformsTo()` with a response record annotated with `@Description` fields. The agent returns a `SocialProofResponse` containing message text, strategy enum, and whether to suppress.

**Rationale**: `responseConformsTo()` auto-generates JSON schema for the LLM, producing more reliable structured output than manual JSON instructions in the prompt. Supported by Google Gemini.

**Alternatives considered**:
- `responseAs()` with manual JSON in prompt: Less reliable, requires prompt engineering for format
- Plain text parsing: Fragile, hard to extract strategy type

## R-005: Event Generator Mechanism

**Decision**: Use Gatling simulations (test-scope) to generate synthetic traffic via HTTP. The simulation sends POST requests to the service's ingestion endpoints, populating products with realistic view/order patterns.

**Rationale**: Gatling is purpose-built for generating realistic traffic patterns. Keeping traffic generation external to the service keeps the service code focused on business logic and avoids mixing demo concerns with production code. The same simulation serves for demo data population, load testing, and stakeholder presentations.

**Alternatives considered**:
- TimedAction inside the service: Mixes demo concerns with production code, harder to vary traffic patterns without redeployment
- Thread-based loop in Bootstrap: Bypasses Akka patterns, no observability
- Consumer-based: No natural event source to consume from at startup

## R-006: View Batching Strategy

**Decision**: The event generator sends pre-batched view counts directly to the entity (e.g., "record 47 views" rather than 47 individual events). The HTTP endpoint also accepts batch counts. No separate batching component needed for the demo.

**Rationale**: For the demo, the simulator is the only event source and it already produces batched counts. A separate batching layer would add complexity without demonstrating additional value. The entity receives `ViewsRecorded(count)` events, not individual view events.

**Alternatives considered**:
- Separate batching TimedAction with in-memory accumulation: Production-appropriate but over-engineered for a self-contained demo
- Endpoint-level batching: Adds statefulness to a stateless component

## R-007: Static Content Serving for Demo UI

**Decision**: Place HTML/CSS/JS in `src/main/resources/static-resources/` and serve via an endpoint using `HttpResponses.staticResource()`. Use `@Get("/**")` wildcard routing for the static files.

**Rationale**: Built-in Akka SDK support, no external web server needed. Keeps the demo fully self-contained.

## R-008: Consumer Triggering Agent Regeneration

**Decision**: A Consumer subscribes to ProductEntity events. On `ViewsRecorded` or `OrderRecorded` events, it calls the SocialProofAgent via ComponentClient and writes the cached message back to the entity.

**Rationale**: Consumers react to events asynchronously, decoupling the signal ingestion path from the AI generation path. The product page read path never touches the LLM.

**Key concern**: Every signal event triggers regeneration. For high-throughput scenarios, this could mean excessive LLM calls. Mitigation: the Consumer can debounce by checking if the cached message is recent enough before calling the agent.