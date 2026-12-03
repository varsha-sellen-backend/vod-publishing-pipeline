package io.github.varshasellen.vod.asset;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Write model of a video asset. {@code version} is incremented on every status change
 * and travels with the AssetPublished event so consumers can order events.
 */
public record Asset(
        UUID id,
        String title,
        String sourceUri,
        AssetStatus status,
        long version,
        Instant createdAt,
        Instant updatedAt) {

    public Asset {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(sourceUri, "sourceUri");
        Objects.requireNonNull(status, "status");
    }

    public static Asset ingested(UUID id, String title, String sourceUri, Instant now) {
        return new Asset(id, title, sourceUri, AssetStatus.INGESTED, 0, now, now);
    }
}
