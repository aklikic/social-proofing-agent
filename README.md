# Social Proofing Agent

An AI-powered social proofing service built on Akka SDK. Generates contextual social proof messages for retail product pages (e.g., "47 people are viewing this right now", "Bought 12 times in the last hour") using an AI agent that selects the most effective strategy based on real-time signals.

See [specs/001-social-proofing-agent/spec.md](specs/001-social-proofing-agent/spec.md) for the full feature specification.

## Build

```shell
mvn compile
```

## Run locally

```shell
mvn compile exec:java
```

## Build container image

```shell
mvn clean install -DskipTests
```

## Deploy

Install the `akka` CLI as documented in [Install Akka CLI](https://doc.akka.io/reference/cli/index.html).

```shell
akka service deploy social-proofing-agent social-proofing-agent:tag-name --push
```

Refer to [Deploy and manage services](https://doc.akka.io/operations/services/deploy-service.html) for more information.
