# Quickstart: Social Proofing Agent

## Prerequisites

- Java 21+
- Maven 3.9+
- Google Gemini API key (set as environment variable)

## Run locally

```bash
# Set Google Gemini API key
export GEMINI_API_KEY=your-key-here

# Compile and run
mvn compile exec:java
```

The service starts and the demo UI is available at http://localhost:9000/

## Generate demo traffic

In a separate terminal, run the Gatling simulation to populate products with realistic traffic:

```bash
# Run the traffic simulation
mvn gatling:test
```

This sends view and order events across 12 demo products with varying traffic profiles (hot, medium, cold). The AI agent automatically generates social proof messages as signals arrive.

## Test the API

```bash
# Get social proof for a product
curl http://localhost:9000/social-proof/ps6-console

# Record views manually
curl -X POST http://localhost:9000/social-proof/ps6-console/views \
  -H "Content-Type: application/json" \
  -d '{"count": 50}'

# Record an order
curl -X POST http://localhost:9000/social-proof/ps6-console/orders

# Get all products with social proof
curl http://localhost:9000/social-proof/products
```

## Run tests

```bash
# Unit tests
mvn test

# Integration tests (includes TestKit)
mvn verify
```

## Deploy to Akka Platform

```bash
# Build container image
mvn clean install -DskipTests

# Deploy (single region)
akka service deploy social-proofing-agent social-proofing-agent:tag-name --push

# Deploy (multi-region)
akka service deploy social-proofing-agent social-proofing-agent:tag-name --push
akka project region add eu-west-1
```