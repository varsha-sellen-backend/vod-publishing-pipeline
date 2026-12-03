package io.github.varshasellen.vod.it;

import static io.github.varshasellen.vod.messaging.MessageMetrics.DEAD_LETTERED;
import static io.github.varshasellen.vod.messaging.MessageMetrics.FAILED;
import static io.github.varshasellen.vod.messaging.MessageMetrics.PROCESSED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.varshasellen.vod.messaging.ProcessAssetMessage;
import io.github.varshasellen.vod.support.FaultInjectingTranscoder;
import io.github.varshasellen.vod.support.RecordingMessagePublisher;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.Topic;
import software.amazon.awssdk.services.sqs.SqsClient;

/** One test per acceptance criterion in specs/vod-publishing-pipeline.md (AC10 runs in CI). */
class PipelineIT extends IntegrationTestBase {

    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    private static SqsClient sqs;
    private static SnsClient sns;

    @Autowired
    RecordingMessagePublisher publisher;

    @Autowired
    FaultInjectingTranscoder transcoder;

    @BeforeAll
    static void clients() {
        sqs = LocalAwsResources.sqs(LOCALSTACK);
        sns = LocalAwsResources.sns(LOCALSTACK);
    }

    @AfterAll
    static void closeClients() {
        sqs.close();
        sns.close();
    }

    @Test
    @DisplayName("AC1: POST /assets returns 202 INGESTED and queues exactly one message")
    void ac1_registerQueuesOneMessage() {
        ResponseEntity<JsonNode> response = register("Match highlights", "s3://ingest/match.mp4");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        UUID id = idOf(response);
        assertThat(response.getBody().path("status").asText()).isEqualTo("INGESTED");
        assertThat(response.getHeaders().getLocation()).hasPath("/assets/" + id);
        assertThat(publisher.processingJobs()).filteredOn(m -> m.assetId().equals(id)).hasSize(1);
    }

    @Test
    @DisplayName("AC2: the worker publishes the asset with 2 renditions")
    void ac2_workerPublishesWithTwoRenditions() {
        UUID id = idOf(register("Match highlights", "s3://ingest/match.mp4"));

        await().atMost(TIMEOUT).until(() -> assetStatus(id).equals("PUBLISHED"));

        JsonNode asset = getAsset(id).getBody();
        assertThat(asset.path("version").asLong()).isEqualTo(2);
        assertThat(asset.path("renditions").findValuesAsText("resolution")).containsExactly("720p", "1080p");
    }

    @Test
    @DisplayName("AC3: the same message delivered twice creates no duplicate renditions")
    void ac3_duplicateDeliveryIsIdempotent() {
        UUID id = idOf(register("Match highlights", "s3://ingest/match.mp4"));
        await().atMost(TIMEOUT).until(() -> assetStatus(id).equals("PUBLISHED"));
        ProcessAssetMessage original = publisher.processingJobs().stream()
                .filter(m -> m.assetId().equals(id)).findFirst().orElseThrow();
        double processedBefore = counter(PROCESSED, "processing");

        String body = "{\"messageId\":\"" + original.messageId() + "\",\"assetId\":\"" + id + "\"}";
        String queueUrl = queueUrl(LocalAwsResources.PROCESSING_QUEUE);
        sqs.sendMessage(b -> b.queueUrl(queueUrl).messageBody(body));
        sqs.sendMessage(b -> b.queueUrl(queueUrl).messageBody(body));

        await().atMost(TIMEOUT).until(() -> counter(PROCESSED, "processing") >= processedBefore + 2);
        JsonNode asset = getAsset(id).getBody();
        assertThat(asset.path("renditions")).hasSize(2);
        assertThat(asset.path("version").asLong()).isEqualTo(2);
        assertThat(transcoder.attemptsFor(id)).isEqualTo(1);
    }

    @Test
    @DisplayName("AC4: after 3 failed attempts the message is dead-lettered and the asset is FAILED")
    void ac4_failingJobIsDeadLetteredAfterThreeAttempts() {
        double deadLetteredBefore = counter(DEAD_LETTERED, "processing");
        UUID id = idOf(register("Corrupt upload",
                "s3://ingest/" + FaultInjectingTranscoder.FAIL_MARKER + ".mp4"));

        await().atMost(TIMEOUT).until(() -> assetStatus(id).equals("FAILED"));

        assertThat(transcoder.attemptsFor(id)).isEqualTo(LocalAwsResources.MAX_RECEIVE_COUNT);
        assertThat(counter(DEAD_LETTERED, "processing")).isGreaterThanOrEqualTo(deadLetteredBefore + 1);
        assertThat(getAsset(id).getBody().path("renditions")).isEmpty();
    }

    @Test
    @DisplayName("AC5: the AssetPublished event reaches the DynamoDB catalog")
    void ac5_publishedAssetAppearsInCatalog() {
        UUID id = idOf(register("Match highlights", "s3://ingest/match.mp4"));

        await().atMost(TIMEOUT).until(() -> getCatalog(id).getStatusCode() == HttpStatus.OK);

        JsonNode entry = getCatalog(id).getBody();
        assertThat(entry.path("title").asText()).isEqualTo("Match highlights");
        assertThat(entry.path("version").asLong()).isEqualTo(2);
        assertThat(entry.path("renditions")).hasSize(2);
        assertThat(publisher.publishedEvents()).anyMatch(e -> e.assetId().equals(id) && e.version() == 2);
    }

    @Test
    @DisplayName("AC6: the catalog ignores an event older than or equal to the stored version")
    void ac6_catalogIgnoresStaleEvents() {
        UUID id = UUID.randomUUID();
        publishEvent(id, "Current title", 5);
        await().atMost(TIMEOUT).until(() -> getCatalog(id).getStatusCode() == HttpStatus.OK);

        double processedBefore = counter(PROCESSED, "catalog");
        publishEvent(id, "Older title", 3);
        publishEvent(id, "Duplicate title", 5);
        await().atMost(TIMEOUT).until(() -> counter(PROCESSED, "catalog") >= processedBefore + 2);

        await().during(Duration.ofSeconds(2)).atMost(TIMEOUT).untilAsserted(() -> {
            JsonNode entry = getCatalog(id).getBody();
            assertThat(entry.path("version").asLong()).isEqualTo(5);
            assertThat(entry.path("title").asText()).isEqualTo("Current title");
        });
    }

    @Test
    @DisplayName("AC7: an unknown id returns 404 with an RFC 7807 body")
    void ac7_unknownIdReturnsProblemDetail() {
        UUID unknown = UUID.randomUUID();

        for (ResponseEntity<JsonNode> response : List.of(getAsset(unknown), getCatalog(unknown))) {
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
            assertThat(response.getBody().path("status").asInt()).isEqualTo(404);
            assertThat(response.getBody().path("title").asText()).isEqualTo("Asset not found");
            assertThat(response.getBody().path("detail").asText()).contains(unknown.toString());
        }
    }

    @Test
    @DisplayName("AC7b: an invalid request returns 400 with an RFC 7807 body")
    void ac7b_invalidRequestReturnsProblemDetail() {
        ResponseEntity<JsonNode> response = register("", "s3://ingest/match.mp4");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    @DisplayName("AC8: a malformed message goes straight to the DLQ and does not block the queue")
    void ac8_malformedMessageIsDeadLetteredWithoutBlocking() {
        double deadLetteredBefore = counter(DEAD_LETTERED, "processing");
        String queueUrl = queueUrl(LocalAwsResources.PROCESSING_QUEUE);

        sqs.sendMessage(b -> b.queueUrl(queueUrl).messageBody("this is not json"));
        UUID id = idOf(register("Match highlights", "s3://ingest/match.mp4"));

        await().atMost(TIMEOUT).until(() -> assetStatus(id).equals("PUBLISHED"));
        await().atMost(TIMEOUT).until(() -> counter(DEAD_LETTERED, "processing") >= deadLetteredBefore + 1);
    }

    @Test
    @DisplayName("AC9: processed, failed and dead-lettered counters are exposed")
    void ac9_countersAreExposed() {
        for (String metric : List.of(PROCESSED, FAILED, DEAD_LETTERED)) {
            ResponseEntity<JsonNode> response = http.getForEntity("/actuator/metrics/{name}", JsonNode.class, metric);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody().path("availableTags").findValuesAsText("tag")).contains("queue");
        }
    }

    private static String queueUrl(String name) {
        return sqs.getQueueUrl(b -> b.queueName(name)).queueUrl();
    }

    private static void publishEvent(UUID assetId, String title, long version) {
        String topicArn = sns.listTopics().topics().stream()
                .map(Topic::topicArn)
                .filter(arn -> arn.endsWith(":" + LocalAwsResources.TOPIC))
                .findFirst().orElseThrow();
        String event = """
                {"eventId":"%s","assetId":"%s","title":"%s","version":%d,
                 "renditions":[{"resolution":"720p","uri":"s3://vod-renditions/x/720p/index.m3u8"}],
                 "publishedAt":"2026-12-03T10:00:00Z"}
                """.formatted(UUID.randomUUID(), assetId, title, version);
        sns.publish(b -> b.topicArn(topicArn).message(event));
    }
}
