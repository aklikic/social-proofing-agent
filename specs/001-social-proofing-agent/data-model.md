# Data Model: Social Proofing Agent

## Domain Records

### ProductState

The core state of a product, tracking accumulated counters and cached social proof. ~920 bytes per product.

| Field | Type | Description |
|-------|------|-------------|
| productId | String | Unique product identifier |
| name | String | Product display name |
| category | String | Product category (Electronics & Tech, Home & Garden, Toys) |
| stockLevel | int | Simulated stock level |
| currentViewCount | int | Views accumulated in current period |
| previousViewCount | int | Views from previous period (for trend) |
| currentOrderCount | int | Orders accumulated in current period |
| previousOrderCount | int | Orders from previous period (for trend) |
| cachedMessage | CachedSocialProof | Pre-computed social proof message from agent |
| lastAggregatedAt | Instant | When counters were last rotated |
| recentViewKeys | List\<String\> | Last 10 view idempotency keys (dedup) |
| recentOrderKeys | List\<String\> | Last 10 order idempotency keys (dedup) |

**Derived signals** (computed from counters):
- `trendDirection()` — UP/DOWN/STABLE comparing current vs previous view count
- `trendMultiplier()` — ratio of current to previous view count
- `toSignals()` — produces ProductSignals record for agent input

### CachedSocialProof

| Field | Type | Description |
|-------|------|-------------|
| message | String | Generated social proof copy (e.g., "47 people are viewing this") |
| strategy | Strategy | Which strategy was selected |
| generatedAt | Instant | When the message was generated |

### Strategy (enum)

| Value | Description |
|-------|-------------|
| URGENCY | High views, low orders — create fear of missing out |
| VALIDATION | Low views, high orders — social validation through purchases |
| SCARCITY | Low stock with demand — limited availability pressure |
| TRENDING | Activity significantly higher than previous period |
| NONE | Below threshold — suppress message |

### ProductSignals

Input to the social proofing agent. Computed from ProductState counters.

| Field | Type | Description |
|-------|------|-------------|
| productId | String | Product identifier |
| viewCount | int | Views in current period |
| orderCount | int | Orders in current period |
| trendDirection | TrendDirection | UP, DOWN, or STABLE |
| trendMultiplier | double | Ratio of current to previous period |

### TrendDirection (enum)

| Value | Description |
|-------|-------------|
| UP | Current period views > previous period |
| DOWN | Current period views < previous period |
| STABLE | Roughly equal |

## Events (ProductEvent sealed interface)

| Event | TypeName | Fields | Description |
|-------|----------|--------|-------------|
| ProductUpdated | "product-updated" | String name, String category, int stockLevel | Product catalog info updated |
| ViewsRecorded | "views-recorded" | int count, String idempotencyKey | Pre-aggregated view count received |
| OrderRecorded | "order-recorded" | String idempotencyKey | Order received |
| SignalsAggregated | "signals-aggregated" | ProductSignals signals, Instant aggregatedAt | Bucket period elapsed, counters rotated, triggers agent |
| SocialProofCached | "social-proof-cached" | String message, Strategy strategy, Instant generatedAt | Agent result cached |

## Demo Catalog

Static data, hardcoded in Gatling simulation (not in service code).

| Product ID | Name | Category | Stock Level | Traffic Profile |
|-----------|------|----------|-------------|-----------------|
| tv-samsung-65 | Samsung 65" QLED TV | Electronics & Tech | 12 | Hot |
| laptop-dell-xps | Dell XPS 15 Laptop | Electronics & Tech | 25 | Medium |
| headphones-sony | Sony WH-1000XM5 | Electronics & Tech | 45 | Medium |
| ps6-console | PlayStation 6 | Electronics & Tech | 3 | Hot (scarcity) |
| garden-set-rattan | Rattan Garden Furniture Set | Home & Garden | 8 | Seasonal |
| bbq-weber | Weber Spirit BBQ | Home & Garden | 18 | Medium |
| dyson-v15 | Dyson V15 Vacuum | Home & Garden | 30 | Medium |
| paint-dulux | Dulux White Paint 5L | Home & Garden | 100 | Cold |
| lego-starwars | LEGO Star Wars Set | Toys | 15 | Hot |
| barbie-dreamhouse | Barbie Dreamhouse | Toys | 20 | Medium |
| nerf-elite | Nerf Elite 2.0 | Toys | 50 | Cold |
| board-game-catan | Catan Board Game | Toys | 35 | Medium |

## Validation Rules

- View count must be > 0 when recording views
- Stock level must be >= 0
- Suppression threshold: fewer than 3 views AND 0 orders = no message
- Trend multiplier: calculated as `currentViews / max(previousViews, 1)` to avoid division by zero
- Idempotency: last 10 keys per type retained for deduplication

## State Transitions

```
Empty → Accumulating (ViewsRecorded or OrderRecorded events increment counters)
  → Aggregated (SignalsAggregated rotates counters: current → previous, current reset to 0)
  → Cached (SocialProofCached stores agent result)
  → Accumulating → Aggregated → Cached (cycle continues)
```

No explicit deletion — products exist as long as they have events in the journal.