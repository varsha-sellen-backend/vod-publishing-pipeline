# vod-publishing-pipeline

An event-driven pipeline that takes a video asset from registration to a read-optimised catalog, using SQS, SNS and DynamoDB. It models the VOD side of a streaming platform: asynchronous processing, at-least-once delivery, retries with a dead-letter queue, and a read model that tolerates duplicate and out-of-order events.

The project was written spec first. The rules and acceptance criteria are in [specs/vod-publishing-pipeline.md](specs/vod-publishing-pipeline.md), and every criterion maps to a named test.

**Stack:** Java 21, Spring Boot 3, PostgreSQL + Flyway, AWS SDK v2 (SQS, SNS, DynamoDB), Micrometer, Terraform, Testcontainers + LocalStack, GitHub Actions.

## Flow

```mermaid
flowchart LR
    C[Client] -->|POST /assets| API[Asset API]
    API -->|INGESTED| PG[(PostgreSQL)]
    API --> Q1[[SQS processing]]
    Q1 --> W[Worker]
    W -->|PROCESSING to PUBLISHED<br/>+ 2 renditions| PG
    Q1 -. after 3 attempts .-> DLQ1[[processing DLQ]]
    DLQ1 --> DH[DLQ handler] -->|FAILED| PG
    W -->|AssetPublished v=n| T{{SNS topic}}
    T --> Q2[[SQS catalog]]
    Q2 --> CC[Catalog consumer] -->|only if newer version| DDB[(DynamoDB)]
    Q2 -. after 3 attempts .-> DLQ2[[catalog DLQ]]
    C -->|GET /catalog/id| DDB
```

| Endpoint | Reads from | Notes |
|---|---|---|
| `POST /assets` | | 202 Accepted, `Location: /assets/{id}`, status `INGESTED` |
| `GET /assets/{id}` | PostgreSQL | Write model: status, version, renditions |
| `GET /catalog/{id}` | DynamoDB | Read model, filled by the catalog consumer |
| `GET /actuator/metrics/vod.messages.*` | Micrometer | `processed`, `failed`, `deadlettered`, tagged by queue |

Errors are RFC 7807 `application/problem+json` bodies.

## Design decisions

**At-least-once delivery, so every step is idempotent.** SQS can deliver the same message more than once. The worker handles that at three levels, and the database enforces the last two:

1. A `processed_messages` table keyed by `messageId` turns a redelivered message into a no-op.
2. Status changes are conditional updates (`... where id = ? and status = ?`), so two workers racing on one asset cannot both move it.
3. Renditions have a unique `(asset_id, resolution)` key and are inserted with `on conflict do nothing`.

**SQS owns retries.** The worker never counts attempts. On failure it sets the message's visibility timeout to the backoff delay (5s, then 20s). The queue's redrive policy (`maxReceiveCount = 3`) moves it to the DLQ after the third failure, and a DLQ handler marks the asset `FAILED`. A message that can never succeed (unparseable, or for an unknown asset) skips the retries and goes straight to the DLQ, so it does not hold up the queue.

**Versioned events and a conditional write in the read model.** Each status change increments the asset's `version`, and `AssetPublished` carries it. The catalog consumer writes to DynamoDB with `attribute_not_exists(assetId) OR version < :version`, so an older or duplicate event is dropped by DynamoDB itself, even with several consumers running.

**The dual write is handled, not hidden.** The SNS publish happens after the PostgreSQL commit. If it fails, the processing message is not deleted, the retry publishes again, and the catalog drops any duplicate by version. In production I would replace this with a transactional outbox so an event can never be lost if the process dies between commit and publish. It is listed as a non-goal here to keep the scope honest.

**Ports and small handlers.** Messaging sits behind `MessagePublisher`, storage behind `AssetStore`, `ProcessedMessageStore` and `CatalogStore`. `SqsQueuePoller` only parses, delegates and acknowledges; the business rules live in `ProcessAssetHandler`, `ProcessingDeadLetterHandler` and `CatalogEventHandler`, which is why the handler can be unit tested with in-memory fakes. Time comes from an injected `java.time.Clock`.

## Acceptance criteria and tests

| # | Criterion | Test |
|---|---|---|
| 1 | `POST /assets` returns 202 INGESTED and queues one message | `PipelineIT.ac1_registerQueuesOneMessage` |
| 2 | Worker publishes the asset with 2 renditions | `PipelineIT.ac2_workerPublishesWithTwoRenditions` |
| 3 | Duplicate delivery creates no duplicate renditions | `PipelineIT.ac3_duplicateDeliveryIsIdempotent`, `ProcessAssetHandlerTest` |
| 4 | 3 failed attempts lead to the DLQ and a FAILED asset | `PipelineIT.ac4_failingJobIsDeadLetteredAfterThreeAttempts` |
| 5 | Event reaches DynamoDB, `GET /catalog/{id}` returns it | `PipelineIT.ac5_publishedAssetAppearsInCatalog` |
| 6 | Catalog ignores equal or older versions | `PipelineIT.ac6_catalogIgnoresStaleEvents` |
| 7 | Unknown id returns 404 RFC 7807 | `PipelineIT.ac7_unknownIdReturnsProblemDetail` |
| 8 | Malformed message goes to the DLQ without blocking | `PipelineIT.ac8_malformedMessageIsDeadLetteredWithoutBlocking` |
| 9 | Micrometer counters exposed | `PipelineIT.ac9_countersAreExposed` |
| 10 | Terraform defines the infrastructure, CI validates it | `infra/terraform`, `.github/workflows/ci.yml` |

## Running it

Requirements: Java 21, Maven, Docker, Terraform.

```bash
# Unit tests only (no Docker)
mvn test

# Everything, including the Testcontainers suite against PostgreSQL and LocalStack
mvn verify
```

Run the service locally:

```bash
docker compose up -d

cd infra/terraform
terraform init
terraform apply -var localstack_endpoint=http://localhost:4566 -auto-approve
cd ../..

mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Try it:

```bash
curl -i -X POST localhost:8080/assets \
  -H 'Content-Type: application/json' \
  -d '{"title":"Match highlights","sourceUri":"s3://ingest/match.mp4"}'

curl localhost:8080/assets/<id>
curl localhost:8080/catalog/<id>
curl localhost:8080/actuator/metrics/vod.messages.processed
```

LocalStack is pinned to 3.8.1 because newer images need an auth token.

## Project layout

```
src/main/java/.../vod
  api/          REST controllers and RFC 7807 error handling
  asset/        write model, status rules, PostgreSQL stores, AssetService
  messaging/    message types, MessagePublisher, SqsQueuePoller, RetryPolicy, metrics
  worker/       ProcessAssetHandler, ProcessingDeadLetterHandler
  catalog/      read model, DynamoDB store, catalog consumer
  transcode/    Transcoder port and the mock implementation
  config/       AWS clients, resource lookup, poller wiring
infra/terraform queues, DLQs, topic, subscription, queue policy, DynamoDB table
specs/          the spec this project was built from
```

## Non-goals

Real transcoding, live event streaming, authentication, UI, exactly-once delivery, transactional outbox.
