package io.github.varshasellen.vod.it;

import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.containers.localstack.LocalStackContainer.Service;
import org.testcontainers.utility.DockerImageName;

/**
 * One PostgreSQL and one LocalStack container for the whole test run (singleton pattern),
 * with the AWS resources created before the Spring context starts its pollers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestDoubles.class)
abstract class IntegrationTestBase {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    // Pinned: recent LocalStack images need an auth token, 3.8 does not.
    static final LocalStackContainer LOCALSTACK =
            new LocalStackContainer(DockerImageName.parse("localstack/localstack:3.8.1"))
                    .withServices(Service.SQS, Service.SNS, Service.DYNAMODB);

    static {
        POSTGRES.start();
        LOCALSTACK.start();
        LocalAwsResources.create(LOCALSTACK);
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("vod.aws.endpoint", () -> LOCALSTACK.getEndpoint().toString());
        registry.add("vod.aws.region", LOCALSTACK::getRegion);
        registry.add("vod.aws.access-key", LOCALSTACK::getAccessKey);
        registry.add("vod.aws.secret-key", LOCALSTACK::getSecretKey);
        registry.add("vod.worker.wait-time-seconds", () -> "1");
        registry.add("vod.worker.backoff", () -> "1s,1s");
    }

    @Autowired
    TestRestTemplate http;

    @Autowired
    MeterRegistry meters;

    ResponseEntity<JsonNode> register(String title, String sourceUri) {
        return http.postForEntity("/assets", Map.of("title", title, "sourceUri", sourceUri), JsonNode.class);
    }

    ResponseEntity<JsonNode> getAsset(UUID id) {
        return http.getForEntity("/assets/{id}", JsonNode.class, id);
    }

    ResponseEntity<JsonNode> getCatalog(UUID id) {
        return http.getForEntity("/catalog/{id}", JsonNode.class, id);
    }

    String assetStatus(UUID id) {
        return getAsset(id).getBody().path("status").asText();
    }

    double counter(String name, String queue) {
        Counter counter = meters.find(name).tag("queue", queue).counter();
        return counter == null ? 0 : counter.count();
    }

    static UUID idOf(ResponseEntity<JsonNode> response) {
        return UUID.fromString(response.getBody().path("id").asText());
    }
}
