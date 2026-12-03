package io.github.varshasellen.vod.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Published to SNS when an asset reaches PUBLISHED. {@code version} is the asset version
 * at publish time; consumers use it to drop older or out-of-order events.
 */
public record AssetPublishedEvent(
        UUID eventId,
        UUID assetId,
        String title,
        long version,
        List<PublishedRendition> renditions,
        Instant publishedAt) {

    public AssetPublishedEvent {
        if (eventId == null || assetId == null || title == null || publishedAt == null) {
            throw new IllegalArgumentException("eventId, assetId, title and publishedAt are required");
        }
        if (version < 1) {
            throw new IllegalArgumentException("version must be positive");
        }
        renditions = renditions == null ? List.of() : List.copyOf(renditions);
    }

    public record PublishedRendition(String resolution, String uri) {
    }
}
