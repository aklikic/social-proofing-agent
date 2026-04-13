# HTTP API Contract: Social Proofing Agent

## Product Endpoint

### PUT /products/{productId}

Creates or updates product catalog information.

**Request**:
```json
{
  "name": "PlayStation 6",
  "category": "Electronics & Tech",
  "stockLevel": 3
}
```

**Response 200**:
```json
{
  "productId": "ps6-console",
  "name": "PlayStation 6",
  "category": "Electronics & Tech",
  "stockLevel": 3
}
```

## Ingestion Endpoint

### POST /ingestion/{productId}/views

Records a batch of product views.

**Request**:
```json
{
  "count": 47
}
```

**Response 200**:
```json
{
  "viewCount": 142
}
```

### POST /ingestion/{productId}/orders

Records a product order.

**Response 200**:
```json
{
  "orderCount": 12
}
```

## Social Proof Endpoint

### GET /social-proof/{productId}

Returns the pre-computed social proof message for a product.

**Response 200** (message available):
```json
{
  "productId": "ps6-console",
  "message": "Only 3 left — selling fast!",
  "strategy": "SCARCITY",
  "generatedAt": "2026-04-10T14:30:00Z"
}
```

**Response 200** (no message — below threshold):
```json
{
  "productId": "paint-dulux",
  "message": null,
  "strategy": "NONE",
  "generatedAt": null
}
```

**Response 404** (unknown product):
```json
{
  "error": "Product not found"
}
```

### GET /social-proof/stream

SSE stream of all product updates. Pushes events as the SocialProofView updates (via streaming query with `streamUpdates = true`).

**Response**: `text/event-stream`

```
data: {"productId":"ps6-console","message":"Only 3 left — selling fast!","strategy":"SCARCITY","generatedAt":"2026-04-10T14:30:00Z"}

data: {"productId":"lego-starwars","message":"47 people are viewing this right now","strategy":"URGENCY","generatedAt":"2026-04-10T14:30:05Z"}
```

### GET /social-proof/products

Returns all demo products with their current social proof messages.

**Response 200**:
```json
{
  "products": [
    {
      "productId": "ps6-console",
      "name": "PlayStation 6",
      "category": "Electronics & Tech",
      "stockLevel": 3,
      "viewCount": 247,
      "orderCount": 31,
      "message": "Only 3 left — selling fast!",
      "strategy": "SCARCITY"
    }
  ]
}
```

## Demo UI Endpoint

### GET /

Serves the demo web UI (static HTML page).

### GET /static/**

Serves static resources (CSS, JS, images).