# Tasks: Social Proofing Agent

**Input**: Design documents from `/specs/001-social-proofing-agent/`
**Prerequisites**: plan.md, spec.md, data-model.md, contracts/http-api.md, research.md

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., US1, US2, US3)
- Include exact file paths in descriptions

---

## Phase 1: Setup

**Purpose**: Project initialisation and dependency configuration

- [x] T001 Configure pom.xml with Akka SDK 3.4+, Google Gemini agent dependency, and Gatling test-scope dependency
- [x] T002 Configure application.conf with Gemini API key reference, configurable sliding window durations (view-window=30m, order-window=24h, bucket-size=5m, retention=60m), and suppression thresholds in src/main/resources/application.conf
- [x] T003 Create package structure: domain/, application/, api/ under src/main/java/com/example/socialproofing/

---

## Phase 2: Foundational (Domain Model + Product Entity)

**Purpose**: Core domain records and ProductEntity that ALL user stories depend on

- [x] T004 [P] Create ViewBucket record in src/main/java/com/example/socialproofing/domain/ViewBucket.java
- [x] T005 [P] Create Strategy enum (URGENCY, VALIDATION, SCARCITY, TRENDING, NONE) in src/main/java/com/example/socialproofing/domain/Strategy.java
- [x] T006 [P] Create TrendDirection enum (UP, DOWN, STABLE) in src/main/java/com/example/socialproofing/domain/TrendDirection.java
- [x] T007 [P] Create CachedSocialProof record (message, strategy, generatedAt) in src/main/java/com/example/socialproofing/domain/CachedSocialProof.java
- [x] T008 [P] Create ProductSignals record (productId, viewCount, orderCount, trendDirection, trendMultiplier) in src/main/java/com/example/socialproofing/domain/ProductSignals.java
- [x] T009 Create ProductState record with view buckets, order timestamps, cached message, signalVersion, and derived signal methods that accept configurable window durations as parameters (viewCountInWindow, orderCountInWindow, trendDirection, trendMultiplier) in src/main/java/com/example/socialproofing/domain/ProductState.java
- [x] T010 Create ProductEvent sealed interface (ViewsRecorded, OrderRecorded, ProductUpdated, SocialProofCached) with @TypeName annotations in src/main/java/com/example/socialproofing/domain/ProductEvent.java
- [x] T011 Create ProductState unit tests using short window durations (seconds) to verify sliding window expiry, trend calculation, suppression threshold, and signal version incrementing in src/test/java/com/example/socialproofing/domain/ProductStateTest.java
- [x] T012 Create ProductEntity (Event Sourced Entity) with commands: updateProduct, recordViews, recordOrder, getProductDetails, getSocialProof, cacheSocialProof in src/main/java/com/example/socialproofing/application/ProductEntity.java
- [x] T013 Create ProductEntity unit tests using EventSourcedTestKit covering all commands and event handlers in src/test/java/com/example/socialproofing/application/ProductEntityTest.java
- [x] T014 Create ProductEndpoint with PUT /products/{productId} for catalog setup in src/main/java/com/example/socialproofing/api/ProductEndpoint.java
- [x] T015 Compile and verify with mvn compile

**Checkpoint**: Domain model and ProductEntity ready. Product catalog can be set up via PUT endpoint.

---

## Phase 3: US2 + US3 — Signal Ingestion (Priority: P1)

**Goal**: Ingest product view events (batched, 30-min sliding window) and order events (24-hr sliding window) via HTTP endpoints.

**Independent Test**: POST views/orders for a product, then verify aggregated counts are correct and expired data is excluded.

- [x] T016 [P] [US2] [US3] Create IngestionEndpoint with POST /ingestion/{productId}/views and POST /ingestion/{productId}/orders in src/main/java/com/example/socialproofing/api/IngestionEndpoint.java
- [x] T017 [US2] [US3] Create IngestionEndpoint integration tests: record views and verify count, record orders and verify count, verify window expiry in src/test/java/com/example/socialproofing/api/IngestionEndpointIntegrationTest.java
- [x] T018 [US2] [US3] Compile and verify with mvn verify

**Checkpoint**: Views and orders can be ingested via HTTP. Sliding window aggregation works. Expired data excluded.

---

## Phase 4: US4 — AI-Powered Strategy Selection (Priority: P2)

**Goal**: AI agent selects the best social proof strategy based on signals and product catalog, generates on-brand copy, and caches the result in the entity.

**Independent Test**: Provide different signal combinations and verify the agent selects the appropriate strategy. Verify cached message is stored in entity.

- [x] T019 [US4] Create SocialProofAgent with structured response (responseConformsTo), @FunctionTool getProductDetails calling ProductEntity via ComponentClient, system prompt for strategy selection and copy generation in src/main/java/com/example/socialproofing/application/SocialProofAgent.java
- [x] T020 [US4] Create SocialProofAgent tests with TestModelProvider: test urgency, validation, scarcity, trending, and suppression strategies in src/test/java/com/example/socialproofing/application/SocialProofAgentTest.java
- [x] T021 [US4] Create SocialProofConsumer subscribing to ProductEntity events (ViewsRecorded, OrderRecorded), extracting signals from event, calling agent, writing cached result back with signalVersion in src/main/java/com/example/socialproofing/application/SocialProofConsumer.java
- [x] T022 [US4] Compile and verify with mvn verify

**Checkpoint**: Signal events trigger agent regeneration. Cached messages stored in entity with version-based concurrency control.

---

## Phase 5: US1 — View Social Proof Message (Priority: P1)

**Goal**: Product page requests return pre-computed cached social proof messages with no LLM on the read path.

**Independent Test**: Set up product with signals, wait for agent to cache a message, GET the social proof endpoint and verify response.

- [x] T023 [P] [US1] Create SocialProofView projecting from ProductEntity events (ProductUpdated, ViewsRecorded, OrderRecorded, SocialProofCached) with getProducts query and streamProducts streaming query (streamUpdates = true) in src/main/java/com/example/socialproofing/application/SocialProofView.java
- [x] T024 [US1] Create SocialProofEndpoint with GET /social-proof/{productId} (reads entity), GET /social-proof/products (queries view), and GET /social-proof/stream (SSE via view streaming query) in src/main/java/com/example/socialproofing/api/SocialProofEndpoint.java
- [x] T025 [US1] Create SocialProofEndpoint integration test: full round-trip — PUT product, POST views/orders, wait for cached message, GET social proof and verify response in src/test/java/com/example/socialproofing/api/SocialProofEndpointIntegrationTest.java
- [x] T026 [US1] Create integration test for suppression: product with low activity returns no message in src/test/java/com/example/socialproofing/api/SocialProofEndpointIntegrationTest.java
- [x] T027 [US1] Compile and verify with mvn verify

**Checkpoint**: Full end-to-end flow works. Ingest signals → agent generates message → cached read returns message. Suppression works for low-activity products.

---

## Phase 6: US5 — Simulated Event Generator (Priority: P2)

**Goal**: Gatling simulation generates realistic traffic across 12 demo products with varying traffic profiles.

**Independent Test**: Run simulation against running service, verify products show varying activity levels and social proof messages.

- [x] T028 [US5] Create Gatling SocialProofSimulation with hardcoded demo catalog (12 products, 3 categories, traffic profiles), warm-up scenario (PUT catalog + initial traffic burst), steady-state scenario (~10 events/sec), and peak scenario in src/test/java/com/example/socialproofing/simulation/SocialProofSimulation.java
- [ ] T029 [US5] Test simulation: start service locally, run Gatling, verify products have cached messages via GET /social-proof/products

**Checkpoint**: Demo can be populated with realistic traffic. Different products show different strategies based on their traffic profiles.

---

## Phase 7: US6 — Demo Web UI (Priority: P3)

**Goal**: Simple web page showing a grid of products with live social proof messages, auto-refreshing.

**Independent Test**: Open browser, see product grid with social proof messages updating periodically.

- [x] T030 [P] [US6] Create index.html with three tabs: (1) Social Proof tab — product grid with live social proof messages and strategy indicators, updated via SSE on GET /social-proof/stream with polling fallback; (2) Products tab — form to add/edit products (ID, name, category dropdown, stock level → PUT /products); (3) Ingestion tab — per-product controls to send views (count input → POST /ingestion/.../views) and orders (→ POST /ingestion/.../orders) in src/main/resources/static-resources/index.html
- [x] T031 [P] [US6] Create style.css with product card layout, strategy-based visual differentiation (colour/icon per strategy), category styling, form styling, and responsive grid in src/main/resources/static-resources/style.css
- [x] T032 [US6] Create DemoUIEndpoint serving static resources via HttpResponses.staticResource() in src/main/java/com/example/socialproofing/api/DemoUIEndpoint.java
- [ ] T033 [US6] Verify UI: start service, add a product via UI form, send views/orders via UI controls, confirm social proof message appears and updates in real-time via SSE

**Checkpoint**: Stakeholder-ready demo UI. Products display with live social proof messages that refresh automatically.

---

## Phase 8: US7 — Multi-Region Deployment (Priority: P2)

**Goal**: Deploy to multiple regions and verify signal replication across regions.

**Independent Test**: Deploy to two regions, generate traffic in region A, verify messages visible in region B.

- [ ] T034 [US7] Deploy service to Akka Platform in primary region using akka service deploy
- [ ] T035 [US7] Add second region to project using akka project region add
- [ ] T036 [US7] Run Gatling simulation against region A, query social proof from region B, verify signals replicated
- [ ] T037 [US7] Verify availability: confirm service continues serving from region B if region A is unavailable

**Checkpoint**: Multi-region deployment working. Signals replicate globally. Service survives regional outage.

---

## Phase 9: Polish & Cross-Cutting Concerns

- [ ] T038 [P] Update README.md with project overview, architecture, quickstart, and curl examples
- [ ] T039 Run full mvn verify to confirm all tests pass
- [ ] T040 Run Gatling simulation end-to-end and verify all 4 strategies demonstrated across product catalog

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: No dependencies — start immediately
- **Phase 2 (Foundational)**: Depends on Phase 1 — BLOCKS all user stories
- **Phase 3 (US2+US3 Ingestion)**: Depends on Phase 2
- **Phase 4 (US4 Agent)**: Depends on Phase 2 (uses ProductEntity)
- **Phase 5 (US1 Read)**: Depends on Phase 3 + Phase 4 (needs signals + cached messages)
- **Phase 6 (US5 Gatling)**: Depends on Phase 3 + Phase 4 (needs ingestion + agent working)
- **Phase 7 (US6 UI)**: Depends on Phase 5 + Phase 6 (needs read endpoint + traffic)
- **Phase 8 (US7 Multi-Region)**: Depends on Phase 5 (needs working service)
- **Phase 9 (Polish)**: Depends on all desired phases complete

### User Story Dependencies

```
Phase 1 (Setup)
  └── Phase 2 (Foundational: domain + entity)
        ├── Phase 3 (US2+US3: signal ingestion) ──┐
        └── Phase 4 (US4: agent + consumer) ──────┤
                                                   └── Phase 5 (US1: social proof read)
                                                         ├── Phase 6 (US5: Gatling simulation)
                                                         │     └── Phase 7 (US6: demo UI)
                                                         └── Phase 8 (US7: multi-region)
```

### Parallel Opportunities

- Phase 3 (Ingestion) and Phase 4 (Agent) can run in parallel after Phase 2
- Within Phase 2: T004-T008 (domain records) can all run in parallel
- Within Phase 7: T029 and T030 (HTML + CSS) can run in parallel

---

## Implementation Strategy

### MVP First (Phases 1-5)

1. Complete Phase 1: Setup
2. Complete Phase 2: Foundational (domain + entity)
3. Complete Phase 3: Signal ingestion (views + orders)
4. Complete Phase 4: Agent + consumer (strategy selection + caching)
5. Complete Phase 5: Social proof read endpoint
6. **STOP and VALIDATE**: Full end-to-end flow via curl
7. Demo-ready via API calls

### Full Demo (add Phases 6-7)

8. Complete Phase 6: Gatling simulation (populate demo data)
9. Complete Phase 7: Demo web UI
10. **STOP and VALIDATE**: Open browser, see live social proof

### Production-Ready (add Phase 8)

11. Complete Phase 8: Multi-region deployment
12. Complete Phase 9: Polish

### Parallel Team Strategy

With two developers after Phase 2:
- Developer A: Phase 3 (Ingestion) → Phase 5 (Read endpoint)
- Developer B: Phase 4 (Agent + Consumer) → Phase 6 (Gatling)
- Together: Phase 7 (UI) → Phase 8 (Multi-region)