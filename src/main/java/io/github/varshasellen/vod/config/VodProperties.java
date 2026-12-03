package io.github.varshasellen.vod.config;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("vod")
public record VodProperties(Aws aws, Resources resources, Worker worker) {

    /** {@code endpoint}, {@code accessKey} and {@code secretKey} are only set for LocalStack. */
    public record Aws(String region, URI endpoint, String accessKey, String secretKey) {
    }

    public record Resources(
            String processingQueue,
            String processingDlq,
            String catalogQueue,
            String catalogDlq,
            String assetPublishedTopic,
            String catalogTable) {
    }

    public record Worker(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("10") int waitTimeSeconds,
            @DefaultValue("5") int maxMessages,
            @DefaultValue("3") int maxAttempts,
            @DefaultValue({"5s", "20s"}) List<Duration> backoff) {
    }
}
