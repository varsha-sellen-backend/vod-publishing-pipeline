# Spec: VOD publishing pipeline

## Goal
Register a video asset, process it asynchronously, publish it, and expose it in a read-optimised catalog.

## Flow
POST /assets -> PostgreSQL (INGESTED) -> SQS processing queue -> worker -> asset PUBLISHED -> SNS AssetPublished event -> SQS catalog queue -> catalog consumer -> DynamoDB -> GET /catalog/{id}

GET /assets/{id} reads the write model (PostgreSQL). GET /catalog/{id} reads the read model (DynamoDB).

## Rules
- Asset status: INGESTED, PROCESSING, PUBLISHED, FAILED. Allowed transitions: INGESTED -> PROCESSING -> PUBLISHED, and PROCESSING -> FAILED. Any other transition is rejected.
- A successful processing run creates exactly two renditions (720p and 1080p), each with its own record.
- Every message body carries an assetId and a messageId (UUID set by the producer). Delivery is at least once, so handlers must be idempotent.
- Idempotency is enforced in the database, not only in code: a processed_messages table keyed by messageId, plus a unique constraint on (asset_id, resolution) in renditions.
- A message is attempted at most 3 times (SQS maxReceiveCount = 3). Between attempts the worker extends the visibility timeout with backoff (for example 5s, 20s). After the 3rd failure SQS moves the message to the processing DLQ.
- A DLQ handler reads the processing DLQ and marks the asset FAILED. The worker itself never guesses that a message is on its last attempt.
- Mock transcoding is behind a Transcoder interface. A test implementation fails every attempt for a source URI containing a marker, so failures are reproducible in tests.
- The asset row has a version column, incremented on every status change. Each AssetPublished event carries that version.
- The SNS publish happens after the database commit. If the publish fails, the processing message is not deleted, so redelivery publishes again. Duplicate events are safe because the catalog consumer is idempotent by version.
- The catalog consumer writes to DynamoDB with a conditional write: store only if the item does not exist or the stored version is lower. An equal or older version is ignored and the message is still deleted.

## Acceptance criteria
1. POST /assets returns 202 with status INGESTED, a Location header for /assets/{id}, and puts exactly one message on the processing queue.
2. The worker moves the asset to PROCESSING and then PUBLISHED with 2 renditions.
3. Delivering the same message twice creates no duplicate renditions and no second status change.
4. A job that fails on all 3 attempts lands in the processing DLQ, and the DLQ handler marks the asset FAILED.
5. Publishing sends an AssetPublished event to SNS, the catalog consumer stores it in DynamoDB, and GET /catalog/{id} returns it.
6. The catalog consumer ignores an event whose version is equal to or older than the stored one.
7. An unknown id on GET /assets/{id} or GET /catalog/{id} returns 404 with an RFC 7807 problem body.
8. A malformed message (unparseable body or missing assetId) is not retried: it is sent straight to the DLQ and does not block the other messages in the queue.
9. Micrometer counters for processed, failed and dead-lettered messages are exposed on /actuator/metrics.
10. Terraform defines the processing queue and its DLQ, the catalog queue and its DLQ, the SNS topic, the topic to catalog queue subscription (raw message delivery) and the DynamoDB table. CI runs terraform fmt -check and terraform validate.

## Design constraints
- Java 21, Spring Boot 3, AWS SDK v2.
- Assets, renditions and processed_messages in PostgreSQL, migrations with Flyway. The catalog read model in DynamoDB.
- Messaging behind a MessagePublisher interface. Each store behind its own interface.
- Message handling lives in small handler classes. Listeners only parse, delegate and acknowledge, with no business logic.
- Inject java.time.Clock for all timestamps.
- Integration tests run against PostgreSQL and LocalStack using Testcontainers. Each acceptance criterion maps to at least one named test.

## Non-goals
Real transcoding, live event streaming, authentication, UI, exactly-once delivery, transactional outbox (noted as the production upgrade in the README).
