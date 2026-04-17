# Diagrams: Social Proofing Agent

**Feature**: Social Proofing Agent | **Plan**: [plan.md](plan.md)

## Color Conventions

| Flow Type | Color | Hex |
|-----------|-------|-----|
| Submission / ingestion | blue | `#2196F3` |
| Processing / agent generation | amber | `#FF9800` |
| Delivery / cached read | green | `#4CAF50` |

---

## 1. Component Dependencies

```mermaid
flowchart TD
    subgraph ext["External / Out of Scope"]
        GS([Gatling Simulation])
        LLM([LLM Provider])
        Browser([Browser])
    end

    subgraph api["API Layer"]
        PE_EP[ProductEndpoint]
        IE[IngestionEndpoint]
        SP_EP[SocialProofEndpoint]
        UI_EP[DemoUIEndpoint]
    end

    subgraph application["Application Layer"]
        PE[ProductEntity]
        AG[SocialProofAgent]
        CO[SocialProofConsumer]
        VW[SocialProofView]
    end

    GS -.->|"① PUT /products"| PE_EP
    GS -.->|"② POST /ingestion"| IE
    PE_EP -->|"③ updateProduct"| PE
    IE -->|"④ recordViews / recordOrder"| PE
    PE -->|"⑤ events"| CO
    PE -->|"⑤ events"| VW
    CO -->|"⑥ generateMessage"| AG
    AG -->|"⑦ @FunctionTool getProductDetails"| PE
    AG -.->|"⑧ prompt + signals"| LLM
    CO -->|"⑨ cacheSocialProof"| PE
    Browser -.->|"⑩ GET /social-proof"| SP_EP
    SP_EP -->|"⑪ getSocialProof"| PE
    SP_EP -->|"⑪ list + stream"| VW
    Browser -.->|"GET /"| UI_EP

    linkStyle 0,1 stroke:#2196F3,stroke-width:2px
    linkStyle 2,3 stroke:#2196F3,stroke-width:2px
    linkStyle 4,5 stroke:#FF9800,stroke-width:2px
    linkStyle 6,7,8,9 stroke:#FF9800,stroke-width:2px
    linkStyle 10,11,12,13 stroke:#4CAF50,stroke-width:2px

    style GS stroke-dasharray:5 5,stroke:#999,fill:#f5f5f5,color:#333
    style LLM stroke-dasharray:5 5,stroke:#999,fill:#f5f5f5,color:#333
    style Browser stroke-dasharray:5 5,stroke:#999,fill:#f5f5f5,color:#333
```

---

## 2. Sequence Diagram

```mermaid
sequenceDiagram
    participant GS as Gatling
    participant PE_EP as ProductEndpoint
    participant IE as IngestionEndpoint
    participant PE as ProductEntity
    participant CO as SocialProofConsumer
    participant AG as SocialProofAgent
    participant LLM as LLM Provider
    participant VW as SocialProofView
    participant SP as SocialProofEndpoint
    participant UI as Browser

    rect rgb(33,150,243)
        Note over GS,PE: Product Setup
        GS ->> PE_EP: PUT /products/ps6-console {name, category, stockLevel}
        PE_EP ->> PE: updateProduct()
        PE -->> PE_EP: Done
    end

    rect rgb(33,150,243)
        Note over GS,PE: Signal Ingestion
        GS ->> IE: POST /ingestion/ps6-console/views {count: 50}
        IE ->> PE: recordViews(50)
        PE -->> IE: viewCount: 247
    end

    rect rgb(255,152,0)
        Note over PE,LLM: Aggregation + Agent Processing
        Note over PE: Bucket period elapsed
        PE -->> CO: SignalsAggregated event (views=247, orders=31)
        PE -->> VW: SignalsAggregated event (updates view row)
        CO ->> AG: generateMessage(signals)
        AG ->> PE: @FunctionTool getProductDetails(ps6-console)
        PE -->> AG: {name, category: Electronics, stockLevel: 3}
        AG ->> LLM: system prompt + signals + product details
        LLM -->> AG: "Only 3 left - selling fast!"
        AG -->> CO: {message, strategy: SCARCITY}
    end

    rect rgb(255,152,0)
        Note over CO,PE: Cache Result
        CO ->> PE: cacheSocialProof(message, SCARCITY)
        PE -->> VW: SocialProofCached event (updates view row)
    end

    rect rgb(76,175,80)
        Note over UI,PE: Cached Read (no LLM)
        UI ->> SP: GET /social-proof/ps6-console
        SP ->> PE: getSocialProof()
        PE -->> SP: {message, strategy: SCARCITY}
        SP -->> UI: 200 {productId, message, strategy}
    end

    rect rgb(76,175,80)
        Note over UI,VW: Real-Time Streaming
        UI ->> SP: GET /social-proof/stream (SSE)
        SP ->> VW: streaming query (streamUpdates=true)
        VW -->> SP: updated row (ps6-console)
        SP -->> UI: SSE event: {productId, message, strategy}
    end
```
