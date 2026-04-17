# Spec Diagrams: Social Proofing Agent

**Feature**: Social Proofing Agent | **Spec**: [spec.md](spec.md)

## Color Conventions

| Category | Color | Hex |
|----------|-------|-----|
| Primary / P1 stories | blue | `#2196F3` |
| Secondary / P2 stories | amber | `#FF9800` |
| Tertiary / P3+ stories | green | `#4CAF50` |
| Human actor | green | `#4CAF50` |
| External / out-of-scope system | grey dashed | `#f5f5f5` + `stroke-dasharray:5 5,stroke:#999` |

---

## 1. User Journey Map

```mermaid
flowchart TD
    S2([P1: Ingest Product View Counts])
    S3([P1: Ingest Order Events])
    S1([P1: View Social Proof on Product Page])
    S4([P2: AI-Powered Strategy Selection])
    S5([P2: Simulated Event Generator])
    S7([P2: Multi-Region Deployment])
    S6([P3: Demo Web UI])

    S2 -->|"provides view signals"| S1
    S3 -->|"provides order signals"| S1
    S2 -->|"feeds signals to"| S4
    S3 -->|"feeds signals to"| S4
    S4 -->|"selects strategy for"| S1
    S5 -->|"generates traffic for"| S2
    S5 -->|"generates traffic for"| S3
    S6 -->|"displays"| S1
    S7 -->|"replicates"| S1

    style S1 fill:#2196F3,color:#fff
    style S2 fill:#2196F3,color:#fff
    style S3 fill:#2196F3,color:#fff
    style S4 fill:#FF9800,color:#fff
    style S5 fill:#FF9800,color:#fff
    style S7 fill:#FF9800,color:#fff
    style S6 fill:#4CAF50,color:#fff
```

---

## 2. Actor-Goal Overview

```mermaid
flowchart LR
    subgraph actors["Actors"]
        Customer([Customer])
        Demo([Demo Presenter])
    end

    subgraph system["Social Proofing Service"]
        G1[See social proof on product page]
        G2[Ingest view counts and orders]
        G3[AI selects best strategy and generates copy]
        G4[Browse product grid with live updates]
        G5[Populate demo with synthetic traffic]
    end

    subgraph ext["External / Out of Scope"]
        Analytics([Analytics Platform])
        LLM([LLM Provider])
    end

    Customer -->|"views product"| G1
    Demo -->|"opens UI"| G4
    Demo -->|"starts simulator"| G5
    Analytics -.->|"sends pre-aggregated counts"| G2
    G2 -->|"feeds signals to"| G3
    G3 -->|"caches message for"| G1
    G3 -.->|"prompts"| LLM

    style Customer fill:#4CAF50,color:#fff
    style Demo fill:#4CAF50,color:#fff
    style G1 fill:#2196F3,color:#fff
    style G2 fill:#2196F3,color:#fff
    style G3 fill:#FF9800,color:#fff
    style G4 fill:#4CAF50,color:#fff
    style G5 fill:#FF9800,color:#fff
    style Analytics stroke-dasharray:5 5,stroke:#999,fill:#f5f5f5,color:#333
    style LLM stroke-dasharray:5 5,stroke:#999,fill:#f5f5f5,color:#333
```

---

## 3. Entity Relationship Map

```mermaid
flowchart TD
    P([Product])
    SPM([Social Proof Message])
    DPC([Demo Product Catalog])

    P -->|"accumulates signals, produces"| SPM
    DPC -->|"defines"| P

    style P fill:#2196F3,color:#fff
    style SPM fill:#FF9800,color:#fff
    style DPC fill:#4CAF50,color:#fff
```
